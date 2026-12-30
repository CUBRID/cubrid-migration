/*
 * Copyright (C) 2016 CUBRID Corporation.
 *
 * Redistribution and use in source and binary forms, with or without modification,
 * are permitted provided that the following conditions are met:
 *
 * - Redistributions of source code must retain the above copyright notice,
 *   this list of conditions and the following disclaimer.
 *
 * - Redistributions in binary form must reproduce the above copyright notice,
 *   this list of conditions and the following disclaimer in the documentation
 *   and/or other materials provided with the distribution.
 *
 * - Neither the name of the copyright holder nor the names of its contributors
 *   may be used to endorse or promote products derived from this software without
 *   specific prior written permission.
 *
 * THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
 * ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
 * WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED.
 * IN NO EVENT SHALL THE COPYRIGHT OWNER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT,
 * INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING,
 * BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA,
 * OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY,
 * WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE)
 * ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY
 * OF SUCH DAMAGE.
 *
 */
package com.cubrid.cubridmigration.core.engine.importer.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.cubrid.cubridmigration.core.dbobject.Catalog;
import com.cubrid.cubridmigration.core.dbobject.Column;
import com.cubrid.cubridmigration.core.dbobject.Record;
import com.cubrid.cubridmigration.core.dbobject.Schema;
import com.cubrid.cubridmigration.core.dbobject.Table;
import com.cubrid.cubridmigration.core.dbtype.DatabaseType;
import com.cubrid.cubridmigration.core.engine.IMigrationEventHandler;
import com.cubrid.cubridmigration.core.engine.MigrationContext;
import com.cubrid.cubridmigration.core.engine.MigrationDirAndFilesManager;
import com.cubrid.cubridmigration.core.engine.MigrationStatusManager;
import com.cubrid.cubridmigration.core.engine.config.MigrationConfiguration;
import com.cubrid.cubridmigration.core.engine.config.SourceEntryTableConfig;
import com.cubrid.cubridmigration.core.engine.config.SourceTableConfig;
import com.cubrid.cubridmigration.core.engine.executors.IRunnableExecutor;
import com.cubrid.cubridmigration.core.engine.task.RunnableResultHandler;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

/**
 * Covers the final XLSX save of {@link LoadFileImporter}, which both the last export range
 * finishing and the last imported batch can trigger, but only once.
 *
 * <p>The race behind these tests needs two threads to interleave inside one method, so it is
 * reproduced on one thread: the status manager is a spy whose {@code getExpCount()} runs what the
 * import thread would have done at that exact point (switch the table to its next file and finish
 * that file's last batch).
 */
@DisplayName("LoadFileImporter")
class LoadFileImporterTest {

    private static final String OWNER = "HR";
    private static final String TABLE = "orders";

    @Test
    @DisplayName(
            "the export-finished notification saves the file the table is on now, not the one it"
                    + " saw before the import thread switched files")
    void exportFinishedNotification_fileSwitchedBeforeTheTurn_savesTheCurrentXlsxFile() {
        Fixture fixture = new Fixture();
        fixture.status.addExpCount(OWNER, TABLE, 10);
        fixture.importer.handleDataFile("batch1.tmp", fixture.table, 10, 10);
        fixture.status.addImpCount(OWNER, TABLE, 10);
        fixture.status.addExpCount(OWNER, TABLE, 10);
        // Between the notification reading the table's file and checking the counts, the import
        // thread moves the table to its next file and finishes that file's last batch.
        AtomicBoolean switched = new AtomicBoolean();
        doAnswer(
                        invocation -> {
                            if (switched.compareAndSet(false, true)) {
                                fixture.importer.handleDataFile(
                                        "batch2.tmp", fixture.table, 10, 10);
                                fixture.status.addImpCount(OWNER, TABLE, 10);
                            }
                            return invocation.callRealMethod();
                        })
                .when(fixture.status)
                .getExpCount(OWNER, TABLE);

        fixture.status.setExpFinished(OWNER, TABLE);

        List<String> files = fixture.importer.saved;
        assertThat(files).hasSize(2);
        // First save: file A, closed when the import thread switched to the next file.
        assertThat(files.get(0)).endsWith("_orders.xlsx");
        // Second save: the notification's, which must be file B - the last one - and not A.
        assertThat(files.get(1)).endsWith("_orders_2.xlsx");
    }

    @Test
    @DisplayName("the notification saves nothing while exported records are still being imported")
    void exportFinishedNotification_importsBehind_savesNothing() {
        Fixture fixture = new Fixture();
        fixture.status.addExpCount(OWNER, TABLE, 10);
        fixture.importer.handleDataFile("batch1.tmp", fixture.table, 10, 10);

        fixture.status.setExpFinished(OWNER, TABLE);

        assertThat(fixture.importer.saved).isEmpty();
    }

    /**
     * An importer for an XLSX target whose second batch no longer fits the first file. The
     * configuration is a mock because a real one is only reachable through {@code setSrcCatalog()},
     * which also builds the whole target schema; the importer reads just these few values.
     */
    private static final class Fixture {
        final MigrationStatusManager status = spy(new MigrationStatusManager());
        final SourceEntryTableConfig table = new SourceEntryTableConfig();
        final RecordingImporter importer;

        Fixture() {
            table.setOwner(OWNER);
            table.setName(TABLE);

            Catalog catalog = new Catalog();
            catalog.setDatabaseType(DatabaseType.ORACLE);
            MigrationConfiguration config = mock(MigrationConfiguration.class);
            when(config.getSrcCatalog()).thenReturn(catalog);
            when(config.targetIsXLSX()).thenReturn(true);
            when(config.getTargetFilePrefix()).thenReturn("tpch");
            when(config.getDataFileExt()).thenReturn(".xlsx");
            when(config.getDataFileTableName(OWNER, TABLE)).thenReturn(TABLE);

            MigrationDirAndFilesManager files = mock(MigrationDirAndFilesManager.class);
            when(files.getMergeFilesDir()).thenReturn("merge");
            // The first batch fits the file; the second one does not, so the table moves on.
            when(files.isDataFileFull(anyString(), anyInt())).thenReturn(false, true);

            MigrationContext context = mock(MigrationContext.class);
            when(context.getConfig()).thenReturn(config);
            when(context.getDirAndFilesMgr()).thenReturn(files);
            when(context.getStatusMgr()).thenReturn(status);
            when(context.getMergeTaskExe()).thenReturn(mock(IRunnableExecutor.class));
            when(context.getEventsHandler()).thenReturn(mock(IMigrationEventHandler.class));
            importer = new RecordingImporter(context);
        }
    }

    /** Records which XLSX files get saved instead of touching the file system. */
    private static final class RecordingImporter extends LoadFileImporter {
        final List<String> saved = new ArrayList<String>();

        RecordingImporter(MigrationContext context) {
            super(context);
        }

        @Override
        protected void flushAndCloseXlsx(String fileFullName) {
            saved.add(fileFullName);
        }
    }

    @Test
    @DisplayName("importRecords() uses the target table from the mapped owner")
    void importRecords_usesTargetTableFromMappedOwner(@TempDir Path dir) {
        MigrationConfiguration config = new MigrationConfiguration();
        config.setSourceType(MigrationConfiguration.XML);
        config.setDestType(MigrationConfiguration.DEST_DB_UNLOAD);
        config.setTargetCharSet("UTF-8");

        Table firstTarget = targetTable("DB1", "shared", "other_col");
        Table secondTarget = targetTable("DB2", "shared", "target_col");
        config.addTargetTableSchema(firstTarget);
        config.addTargetTableSchema(secondTarget);

        SourceEntryTableConfig mapping = new SourceEntryTableConfig();
        mapping.setName("shared");
        mapping.setOwner("DB2");
        mapping.setTarget("shared");
        mapping.setTargetOwner("DB2");
        mapping.addColumnConfig("source_col", "target_col", true);

        Column sourceColumn = new Column();
        sourceColumn.setName("source_col");
        sourceColumn.setDataType("VARCHAR");
        Record record = new Record();
        record.addColumnValue(sourceColumn, "from_db2");

        MigrationContext context = mock(MigrationContext.class);
        when(context.getConfig()).thenReturn(config);
        when(context.getStatusMgr()).thenReturn(mock(MigrationStatusManager.class));
        when(context.getEventsHandler()).thenReturn(mock(IMigrationEventHandler.class));
        MigrationDirAndFilesManager files = mock(MigrationDirAndFilesManager.class);
        when(context.getDirAndFilesMgr()).thenReturn(files);
        when(files.getMergeFilesDir()).thenReturn(dir.toString());
        when(files.getNewTempFile()).thenReturn(dir.resolve("record").toString());

        TestLoadFileImporter importer = new TestLoadFileImporter(context);

        assertThat(importer.importRecords(mapping, List.of(record))).isEqualTo(1);
    }

    @Test
    @DisplayName("same-named XML tables are written under their own class headers")
    void handleDataFile_keepsSameNamedXmlTablesUnderTheirOwnClassHeaders(@TempDir Path dir)
            throws Exception {
        Catalog catalog = new Catalog();
        catalog.setName("dump");
        catalog.setDatabaseType(DatabaseType.MYSQL);
        for (String owner : List.of("DB1", "DB2")) {
            Schema schema = new Schema();
            schema.setName(owner);
            catalog.addSchema(schema);
        }
        MigrationConfiguration config = new MigrationConfiguration();
        config.setSourceType(MigrationConfiguration.XML);
        config.setDestType(MigrationConfiguration.DEST_DB_UNLOAD);
        config.setSrcCatalog(catalog, false);
        config.setOneTableOneFile(true);
        config.setAddUserSchema(true);
        config.setTargetCharSet("UTF-8");
        config.setTargetFilePrefix("dump");

        MigrationContext context = mock(MigrationContext.class);
        when(context.getConfig()).thenReturn(config);
        when(context.getStatusMgr()).thenReturn(mock(MigrationStatusManager.class));
        when(context.getEventsHandler()).thenReturn(mock(IMigrationEventHandler.class));
        MigrationDirAndFilesManager files = mock(MigrationDirAndFilesManager.class);
        when(context.getDirAndFilesMgr()).thenReturn(files);
        when(files.getMergeFilesDir()).thenReturn(dir.toString());
        IRunnableExecutor executor = mock(IRunnableExecutor.class);
        when(context.getMergeTaskExe()).thenReturn(executor);
        doAnswer(
                        call -> {
                            call.getArgument(0, Runnable.class).run();
                            return null;
                        })
                .when(executor)
                .execute(any());

        LoadFileImporter importer = new LoadFileImporter(context);
        for (String owner : List.of("DB1", "DB2")) {
            SourceEntryTableConfig table = new SourceEntryTableConfig();
            table.setOwner(owner);
            table.setName("SHARED");
            table.setTargetOwner(owner);
            table.setTarget("shared");
            table.addColumnConfig("marker", "marker", true);
            Path batch = dir.resolve(owner + ".tmp");
            Files.writeString(batch, "'FROM_" + owner + "_A'\n'FROM_" + owner + "_B'\n");
            importer.handleDataFile(batch.toString(), table, 2, 2);
        }
        try (Stream<Path> paths = Files.list(dir.resolve("dump/objects"))) {
            List<List<String>> contents = new ArrayList<>();
            for (Path file : paths.toList()) {
                contents.add(Files.readAllLines(file));
            }
            assertThat(contents)
                    .containsExactlyInAnyOrder(
                            List.of(
                                    "%class [DB1].[shared] ([marker])",
                                    "'FROM_DB1_A'", "'FROM_DB1_B'"),
                            List.of(
                                    "%class [DB2].[shared] ([marker])",
                                    "'FROM_DB2_A'", "'FROM_DB2_B'"));
        }
    }

    private static Table targetTable(String owner, String name, String columnName) {
        Table table = new Table();
        table.setOwner(owner);
        table.setName(name);
        Column column = new Column(table);
        column.setName(columnName);
        column.setDataType("VARCHAR");
        table.addColumn(column);
        return table;
    }

    private static class TestLoadFileImporter extends LoadFileImporter {
        TestLoadFileImporter(MigrationContext context) {
            super(context);
        }

        @Override
        protected void handleDataFile(
                String fileName, SourceTableConfig stc, int impCount, int expCount) {}

        @Override
        protected String getLOBDir(String tableName) {
            return "";
        }

        @Override
        protected void sendLOBFile(String fileName, String tableName) {}

        @Override
        protected void sendSchemaFile(
                String fileName,
                RunnableResultHandler listener,
                String objectType,
                String owner,
                String sourceObjectOwner,
                String objectName) {}
    }
}
