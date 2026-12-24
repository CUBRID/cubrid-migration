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
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

import com.cubrid.cubridmigration.core.dbobject.Catalog;
import com.cubrid.cubridmigration.core.dbtype.DatabaseType;
import com.cubrid.cubridmigration.core.engine.IMigrationEventHandler;
import com.cubrid.cubridmigration.core.engine.MigrationContext;
import com.cubrid.cubridmigration.core.engine.MigrationDirAndFilesManager;
import com.cubrid.cubridmigration.core.engine.MigrationStatusManager;
import com.cubrid.cubridmigration.core.engine.config.MigrationConfiguration;
import com.cubrid.cubridmigration.core.engine.config.SourceEntryTableConfig;
import com.cubrid.cubridmigration.core.engine.event.MigrationErrorEvent;
import com.cubrid.cubridmigration.core.engine.event.MigrationEvent;
import com.cubrid.cubridmigration.core.engine.exception.BreakMigrationException;
import com.cubrid.cubridmigration.core.engine.executors.IRunnableExecutor;

import jxl.Cell;
import jxl.Workbook;
import jxl.write.Label;
import jxl.write.WritableSheet;
import jxl.write.WritableWorkbook;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Covers when {@link LoadFileImporter} saves its XLSX files: the final save, which both the last
 * export range finishing and the last imported batch can trigger, but only once, and the save of a
 * full file, which must wait for the merges of that file.
 *
 * <p>The race behind the final save tests needs two threads to interleave inside one method, so it
 * is reproduced on one thread: the status manager is a spy whose {@code getExpCount()} runs what
 * the import thread would have done at that exact point (switch the table to its next file and
 * finish that file's last batch).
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

        // The save of file A is still queued behind its merges, so the only save made here is the
        // notification's, which must be file B - the last one - and not A.
        assertThat(fixture.importer.saved).hasSize(1);
        assertThat(fixture.importer.saved.get(0)).endsWith("_orders_2.xlsx");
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

    @Test
    @DisplayName("every XLSX part file keeps its rows when the merges run after the file switches")
    void handleDataFile_mergesRunAfterFileSwitch_keepsRowsOfEveryXlsxPart(@TempDir Path dir)
            throws Exception {
        Fixture fixture = new Fixture(dir.toString(), ".xlsx", 2);
        fixture.importBatch(fixture.table, xlsx(dir, "1a", "1b"), 2);
        fixture.importBatch(fixture.table, xlsx(dir, "2a", "2b"), 2);
        fixture.importBatch(fixture.table, xlsx(dir, "3a"), 1);
        fixture.status.setExpFinished(OWNER, TABLE);

        fixture.runMergeTasks();

        assertThat(fixture.importer.saved)
                .containsExactly(
                        fixture.part(OWNER, TABLE, ""),
                        fixture.part(OWNER, TABLE, "_2"),
                        fixture.part(OWNER, TABLE, "_3"));
        assertThat(readXlsx(fixture.part(OWNER, TABLE, ""))).containsExactly("1a", "1b");
        assertThat(readXlsx(fixture.part(OWNER, TABLE, "_2"))).containsExactly("2a", "2b");
        assertThat(readXlsx(fixture.part(OWNER, TABLE, "_3"))).containsExactly("3a");
    }

    @Test
    @DisplayName("an XLSX table that fits one file is saved once, with the rows of every batch")
    void handleDataFile_batchesFitOneFile_savesOneXlsxFile(@TempDir Path dir) throws Exception {
        Fixture fixture = new Fixture(dir.toString(), ".xlsx", 4);
        fixture.importBatch(fixture.table, xlsx(dir, "1a", "1b"), 2);
        fixture.importBatch(fixture.table, xlsx(dir, "2a", "2b"), 2);
        fixture.status.setExpFinished(OWNER, TABLE);

        fixture.runMergeTasks();

        assertThat(fixture.importer.saved).containsExactly(fixture.part(OWNER, TABLE, ""));
        assertThat(readXlsx(fixture.part(OWNER, TABLE, "")))
                .containsExactly("1a", "1b", "2a", "2b");
    }

    @Test
    @DisplayName("tables split at the same time keep their own rows, same name in two schemas too")
    void handleDataFile_severalTablesInterleaved_keepsRowsPerTable(@TempDir Path dir)
            throws Exception {
        Fixture fixture = new Fixture(dir.toString(), ".xlsx", 1);
        SourceEntryTableConfig sameName = createTable("SALES", TABLE);
        SourceEntryTableConfig sameOwner = createTable(OWNER, "items");
        fixture.importBatch(fixture.table, xlsx(dir, "hr1"), 1);
        fixture.importBatch(sameName, xlsx(dir, "sales1"), 1);
        fixture.importBatch(sameOwner, xlsx(dir, "items1"), 1);
        fixture.importBatch(sameName, xlsx(dir, "sales2"), 1);
        fixture.importBatch(fixture.table, xlsx(dir, "hr2"), 1);
        fixture.status.setExpFinished(OWNER, TABLE);
        fixture.status.setExpFinished("SALES", TABLE);
        fixture.status.setExpFinished(OWNER, "items");

        fixture.runMergeTasks();

        assertThat(fixture.importer.saved).hasSize(5);
        assertThat(readXlsx(fixture.part(OWNER, TABLE, ""))).containsExactly("hr1");
        assertThat(readXlsx(fixture.part(OWNER, TABLE, "_2"))).containsExactly("hr2");
        assertThat(readXlsx(fixture.part("SALES", TABLE, ""))).containsExactly("sales1");
        assertThat(readXlsx(fixture.part("SALES", TABLE, "_2"))).containsExactly("sales2");
        assertThat(readXlsx(fixture.part(OWNER, "items", ""))).containsExactly("items1");
    }

    @Test
    @DisplayName("a batch that fails to merge does not cost the other batches their rows")
    void handleDataFile_oneBatchFails_savesTheOtherXlsxRows(@TempDir Path dir) throws Exception {
        Fixture fixture = new Fixture(dir.toString(), ".xlsx", 2);
        fixture.importBatch(fixture.table, xlsx(dir, "1a"), 1);
        fixture.importBatch(fixture.table, dir.resolve("missing.xlsx"), 1);
        fixture.importBatch(fixture.table, xlsx(dir, "3a"), 1);
        fixture.status.setExpFinished(OWNER, TABLE);

        fixture.runMergeTasks();

        assertThat(readXlsx(fixture.part(OWNER, TABLE, ""))).containsExactly("1a");
        assertThat(readXlsx(fixture.part(OWNER, TABLE, "_2"))).containsExactly("3a");
    }

    @Test
    @DisplayName("a last batch that fails to merge still leaves the earlier rows saved")
    void handleDataFile_lastBatchFails_savesTheEarlierXlsxRows(@TempDir Path dir) throws Exception {
        Fixture fixture = new Fixture(dir.toString(), ".xlsx", 2);
        fixture.importBatch(fixture.table, xlsx(dir, "1a"), 1);
        fixture.importBatch(fixture.table, dir.resolve("missing.xlsx"), 1);
        fixture.status.setExpFinished(OWNER, TABLE);

        fixture.runMergeTasks();

        assertThat(readXlsx(fixture.part(OWNER, TABLE, ""))).containsExactly("1a");
    }

    @Test
    @DisplayName("a full XLSX file that cannot be saved is reported as a fatal error")
    void flushAndCloseXlsx_splitFileSaveFails_reportsFatalError(@TempDir Path dir)
            throws Exception {
        Fixture fixture = new Fixture(dir.toString(), ".xlsx", 1);
        blockSave(fixture.part(OWNER, TABLE, ""));
        fixture.importBatch(fixture.table, xlsx(dir, "1a"), 1);
        fixture.importBatch(fixture.table, xlsx(dir, "2a"), 1);
        fixture.status.setExpFinished(OWNER, TABLE);

        fixture.runMergeTasks();

        assertSaveFailureReportedOnce(fixture);
        assertThat(readXlsx(fixture.part(OWNER, TABLE, "_2"))).containsExactly("2a");
    }

    @Test
    @DisplayName("the last XLSX file of a table that cannot be saved is reported as a fatal error")
    void flushAndCloseXlsx_lastFileSaveFails_reportsFatalError(@TempDir Path dir) throws Exception {
        Fixture fixture = new Fixture(dir.toString(), ".xlsx", 1);
        blockSave(fixture.part(OWNER, TABLE, ""));
        fixture.importBatch(fixture.table, xlsx(dir, "1a"), 1);
        fixture.status.setExpFinished(OWNER, TABLE);

        fixture.runMergeTasks();

        assertSaveFailureReportedOnce(fixture);
        // The batch itself was merged, so it must not be counted a second time as a failed one.
        assertThat(fixture.status.getImpCount(OWNER, TABLE)).isEqualTo(1);
    }

    /** A folder at the file's path makes writing the file fail on every platform. */
    private static void blockSave(String file) throws IOException {
        Files.createDirectories(Paths.get(file));
    }

    private static void assertSaveFailureReportedOnce(Fixture fixture) {
        List<MigrationErrorEvent> errors = new ArrayList<MigrationErrorEvent>();
        for (MigrationEvent event : fixture.events) {
            if (event instanceof MigrationErrorEvent) {
                errors.add((MigrationErrorEvent) event);
            }
        }
        assertThat(errors).hasSize(1);
        assertThat(errors.get(0).isFatalError()).isTrue();
        assertThat(errors.get(0).getError())
                .isInstanceOf(BreakMigrationException.class)
                .hasRootCauseInstanceOf(IOException.class);
    }

    @Test
    @DisplayName("a split XLS table keeps its rows and never goes through the XLSX save")
    void handleDataFile_xlsTarget_keepsRowsOfEveryPartWithoutXlsxSave(@TempDir Path dir)
            throws Exception {
        Fixture fixture = new Fixture(dir.toString(), ".xls", 2);
        fixture.importBatch(fixture.table, xls(dir, "1a", "1b"), 2);
        fixture.importBatch(fixture.table, xls(dir, "2a"), 1);
        fixture.status.setExpFinished(OWNER, TABLE);

        fixture.runMergeTasks();

        assertThat(fixture.importer.saved).isEmpty();
        assertThat(readXls(fixture.part(OWNER, TABLE, ""))).containsExactly("1a", "1b");
        assertThat(readXls(fixture.part(OWNER, TABLE, "_2"))).containsExactly("2a");
    }

    private static SourceEntryTableConfig createTable(String owner, String name) {
        SourceEntryTableConfig table = new SourceEntryTableConfig();
        table.setOwner(owner);
        table.setName(name);
        return table;
    }

    /** Writes one exported batch, named after its first value. */
    private static Path xlsx(Path dir, String... values) throws IOException {
        Path file = dir.resolve(values[0] + ".xlsx");
        try (XSSFWorkbook workbook = new XSSFWorkbook();
                OutputStream out = Files.newOutputStream(file)) {
            Sheet sheet = workbook.createSheet(TABLE);
            for (int i = 0; i < values.length; i++) {
                sheet.createRow(i).createCell(0).setCellValue(values[i]);
            }
            workbook.write(out);
        }
        return file;
    }

    private static List<String> readXlsx(String file) throws IOException {
        List<String> values = new ArrayList<String>();
        try (InputStream in = Files.newInputStream(Paths.get(file));
                XSSFWorkbook workbook = new XSSFWorkbook(in)) {
            for (Row row : workbook.getSheetAt(0)) {
                values.add(row.getCell(0).getStringCellValue());
            }
        }
        return values;
    }

    /** The XLS counterpart of {@link #xlsx}. */
    private static Path xls(Path dir, String... values) throws Exception {
        Path file = dir.resolve(values[0] + ".xls");
        WritableWorkbook workbook = Workbook.createWorkbook(file.toFile());
        WritableSheet sheet = workbook.createSheet(TABLE, 0);
        for (int i = 0; i < values.length; i++) {
            sheet.addCell(new Label(0, i, values[i]));
        }
        workbook.write();
        workbook.close();
        return file;
    }

    private static List<String> readXls(String file) throws Exception {
        List<String> values = new ArrayList<String>();
        Workbook workbook = Workbook.getWorkbook(new File(file));
        for (Cell cell : workbook.getSheet(0).getColumn(0)) {
            values.add(cell.getContents());
        }
        workbook.close();
        return values;
    }

    /**
     * An importer for an XLSX (or XLS) target that splits files at a given row count. The
     * configuration is a mock because a real one is only reachable through {@code setSrcCatalog()},
     * which also builds the whole target schema; the importer reads just these few values.
     */
    private static final class Fixture {
        final MigrationStatusManager status = spy(new MigrationStatusManager());
        final SourceEntryTableConfig table = createTable(OWNER, TABLE);
        final RecordingImporter importer;

        /** Every event the importer raised, in order. */
        final List<MigrationEvent> events = new ArrayList<MigrationEvent>();

        /** Merge tasks in submission order; like the real queue, they run later than submitted. */
        private final Queue<Runnable> mergeTasks = new ArrayDeque<Runnable>();

        private final String mergeDir;
        private final String extension;

        Fixture() {
            this("merge", ".xlsx", 10);
        }

        Fixture(String mergeDir, String extension, int maxCountPerFile) {
            this.mergeDir = mergeDir;
            this.extension = extension;

            Catalog catalog = new Catalog();
            catalog.setDatabaseType(DatabaseType.ORACLE);
            MigrationConfiguration config = mock(MigrationConfiguration.class);
            when(config.getSrcCatalog()).thenReturn(catalog);
            when(config.targetIsXLSX()).thenReturn(".xlsx".equals(extension));
            when(config.targetIsXLS()).thenReturn(".xls".equals(extension));
            when(config.getMaxCountPerFile()).thenReturn(maxCountPerFile);
            when(config.getTargetCharSet()).thenReturn("UTF-8");
            when(config.getTargetFilePrefix()).thenReturn("tpch");
            when(config.getDataFileExt()).thenReturn(extension);

            // The real row counting decides when a file is full; only the output path is replaced.
            MigrationDirAndFilesManager files = spy(new MigrationDirAndFilesManager(config));
            doReturn(mergeDir).when(files).getMergeFilesDir();

            MigrationContext context = mock(MigrationContext.class);
            when(context.getConfig()).thenReturn(config);
            when(context.getDirAndFilesMgr()).thenReturn(files);
            when(context.getStatusMgr()).thenReturn(status);
            IRunnableExecutor mergeExecutor = mock(IRunnableExecutor.class);
            doAnswer(invocation -> mergeTasks.add(invocation.getArgument(0)))
                    .when(mergeExecutor)
                    .execute(any(Runnable.class));
            when(context.getMergeTaskExe()).thenReturn(mergeExecutor);
            IMigrationEventHandler eventHandler = mock(IMigrationEventHandler.class);
            doAnswer(invocation -> events.add(invocation.getArgument(0)))
                    .when(eventHandler)
                    .handleEvent(any(MigrationEvent.class));
            when(context.getEventsHandler()).thenReturn(eventHandler);
            importer = new RecordingImporter(context);
        }

        /** Hands one exported batch to the importer, as an import thread does. */
        void importBatch(SourceEntryTableConfig source, Path file, int count) {
            status.addExpCount(source.getOwner(), source.getName(), count);
            importer.handleDataFile(file.toString(), source, count, count);
        }

        /** The path of a table's data file; {@code suffix} is empty for its first part. */
        String part(String owner, String name, String suffix) {
            return Paths.get(mergeDir, owner, "objects")
                    .resolve("tpch_" + owner + "_" + name + suffix + extension)
                    .toString();
        }

        void runMergeTasks() {
            Runnable task;
            while ((task = mergeTasks.poll()) != null) {
                task.run();
            }
        }
    }

    /** Records which XLSX files get saved, in order. */
    private static final class RecordingImporter extends LoadFileImporter {
        final List<String> saved = new ArrayList<String>();

        RecordingImporter(MigrationContext context) {
            super(context);
        }

        @Override
        protected void flushAndCloseXlsx(String fileFullName) {
            saved.add(fileFullName);
            super.flushAndCloseXlsx(fileFullName);
        }
    }
}
