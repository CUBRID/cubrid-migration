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
package com.cubrid.cubridmigration.core.engine.exporter.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import com.cubrid.cubridmigration.core.dbobject.Record;
import com.cubrid.cubridmigration.core.engine.MigrationStatusManager;
import com.cubrid.cubridmigration.core.engine.RecordExportedListener;
import com.cubrid.cubridmigration.core.engine.config.MigrationConfiguration;
import com.cubrid.cubridmigration.core.engine.config.SourceEntryTableConfig;
import com.cubrid.cubridmigration.core.engine.executors.IRunnableExecutor;
import com.cubrid.cubridmigration.mysql.meta.MySQLXMLSchemaParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.helpers.AttributesImpl;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.xml.parsers.SAXParserFactory;

@DisplayName("PerformMYSQLXMLDataReader")
class PerformMYSQLXMLDataReaderTest {

    @Test
    @DisplayName("same-named tables are routed to their respective database sections")
    void sameNamedTables_areRoutedByDatabase() throws Exception {
        MigrationConfiguration config = new MigrationConfiguration();
        SourceEntryTableConfig firstTable = sourceTable("db1", "shared");
        SourceEntryTableConfig secondTable = sourceTable("db2", "shared");
        config.addExpEntryTableCfg(firstTable);
        config.addExpEntryTableCfg(secondTable);

        List<SourceEntryTableConfig> startedTables = new ArrayList<>();
        PerformMYSQLXMLDataReader reader = new PerformMYSQLXMLDataReader();
        reader.setConfig(config);
        reader.setOneNewRecord(
                new RecordExportedListener() {
                    @Override
                    public void processRecords(String tableName, List<Record> records) {}

                    @Override
                    public void startExportTable(String tableName) {}

                    @Override
                    public void endExportTable(String tableName) {}

                    @Override
                    public void startExportTable(SourceEntryTableConfig table) {
                        startedTables.add(table);
                    }
                });

        reader.startElement("", "", "database", named("db1"));
        reader.startElement("", "", "table_data", named("shared"));
        reader.endElement("", "", "table_data");
        reader.startElement("", "", "database", named("db2"));
        reader.startElement("", "", "table_data", named("shared"));
        reader.endElement("", "", "table_data");

        assertThat(startedTables).containsExactly(firstTable, secondTable);
        assertThat(reader.isParsingCompleted()).isTrue();
    }

    @Test
    @DisplayName("parsing is complete only after every configured table has finished")
    void parsingCompleted_countsEachDatabaseTableSeparately() throws Exception {
        MigrationConfiguration config = new MigrationConfiguration();
        SourceEntryTableConfig first = sourceTable("db1", "shared");
        SourceEntryTableConfig second = sourceTable("db2", "shared");
        config.addExpEntryTableCfg(first);
        config.addExpEntryTableCfg(second);

        PerformMYSQLXMLDataReader reader = noOpReader(config);

        reader.startElement("", "", "database", named("db1"));
        reader.startElement("", "", "table_data", named("shared"));
        assertThat(reader.isParsingCompleted()).isFalse();
        reader.endElement("", "", "table_data");

        reader.startElement("", "", "table_data", named("shared"));
        reader.endElement("", "", "table_data");
        assertThat(reader.isParsingCompleted()).isFalse();

        reader.startElement("", "", "database", named("db2"));
        reader.startElement("", "", "table_data", named("shared"));
        reader.endElement("", "", "table_data");
        assertThat(reader.isParsingCompleted()).isTrue();
    }

    @Test
    @DisplayName("a single-database dump without a database element still works")
    void singleDatabaseDump_noSchemaName_tableIsSelected() throws Exception {
        MigrationConfiguration config = new MigrationConfiguration();
        SourceEntryTableConfig table = sourceTable(null, "orders");
        config.addExpEntryTableCfg(table);

        List<SourceEntryTableConfig> startedTables = new ArrayList<>();
        PerformMYSQLXMLDataReader reader = new PerformMYSQLXMLDataReader();
        reader.setConfig(config);
        reader.setOneNewRecord(
                new RecordExportedListener() {
                    @Override
                    public void processRecords(String tableName, List<Record> records) {}

                    @Override
                    public void startExportTable(String tableName) {}

                    @Override
                    public void endExportTable(String tableName) {}

                    @Override
                    public void startExportTable(SourceEntryTableConfig t) {
                        startedTables.add(t);
                    }
                });

        reader.startElement("", "", "table_data", named("orders"));
        reader.endElement("", "", "table_data");

        assertThat(startedTables).containsExactly(table);
        assertThat(reader.isParsingCompleted()).isTrue();
    }

    @Test
    @DisplayName("a column only the second database's table has is read")
    void columnOnlyInSecondDatabase_isRead() throws Exception {
        String xml =
                "<mysqldump><database name='DB1'><table_structure name='shared'>"
                        + "<field Field='col_a' Type='varchar(10)' Null='YES'/></table_structure>"
                        + "</database><database name='DB2'><table_structure name='shared'>"
                        + "<field Field='col_b' Type='varchar(10)' Null='YES'/></table_structure>"
                        + "<table_data name='shared'><row><field name='col_b'>x</field></row>"
                        + "</table_data></database></mysqldump>";
        MySQLXMLSchemaParser parser = new MySQLXMLSchemaParser();
        SAXParserFactory.newInstance()
                .newSAXParser()
                .parse(new InputSource(new StringReader(xml)), parser);
        MigrationConfiguration config = new MigrationConfiguration();
        config.setSourceType("xml");
        config.setSrcCatalog(parser.getCatalog(), true);

        List<String> owners = new ArrayList<>();
        List<Record> exported = new ArrayList<>();
        IRunnableExecutor executor = mock(IRunnableExecutor.class);
        doAnswer(
                        call -> {
                            call.getArgument(0, Runnable.class).run();
                            return null;
                        })
                .when(executor)
                .execute(any());
        PerformMYSQLXMLDataReader reader = new PerformMYSQLXMLDataReader();
        reader.setConfig(config);
        reader.setExecutor(executor);
        reader.setStatusManager(mock(MigrationStatusManager.class));
        reader.setInvalidateChars(Collections.emptyList());
        reader.setOneNewRecord(
                new RecordExportedListener() {
                    @Override
                    public void processRecords(String tableName, List<Record> records) {}

                    @Override
                    public void startExportTable(String tableName) {}

                    @Override
                    public void endExportTable(String tableName) {}

                    @Override
                    public void processRecords(SourceEntryTableConfig table, List<Record> records) {
                        owners.add(table.getOwner());
                        exported.addAll(records);
                    }
                });

        SAXParserFactory.newInstance()
                .newSAXParser()
                .parse(new InputSource(new StringReader(xml)), reader);

        assertThat(owners).containsExactly("DB2");
        assertThat(exported).hasSize(1);
        assertThat(exported.get(0).getColumnValueMap()).containsEntry("col_b", "x");
    }

    @Test
    @DisplayName("a table is reported finished only after its last parsing task has run")
    void endExportTable_waitsForTheLastParsingTask() throws Exception {
        String xml =
                "<mysqldump><database name='DB1'><table_structure name='shared'>"
                        + "<field Field='col_a' Type='varchar(10)' Null='YES'/></table_structure>"
                        + "<table_data name='shared'><row><field name='col_a'>x</field></row>"
                        + "</table_data></database></mysqldump>";
        MySQLXMLSchemaParser parser = new MySQLXMLSchemaParser();
        SAXParserFactory.newInstance()
                .newSAXParser()
                .parse(new InputSource(new StringReader(xml)), parser);
        MigrationConfiguration config = new MigrationConfiguration();
        config.setSourceType("xml");
        config.setSrcCatalog(parser.getCatalog(), true);

        List<Runnable> queued = new ArrayList<>();
        IRunnableExecutor executor = mock(IRunnableExecutor.class);
        doAnswer(
                        call -> {
                            queued.add(call.getArgument(0, Runnable.class));
                            return null;
                        })
                .when(executor)
                .execute(any());
        List<String> events = new ArrayList<>();
        PerformMYSQLXMLDataReader reader = new PerformMYSQLXMLDataReader();
        reader.setConfig(config);
        reader.setExecutor(executor);
        reader.setStatusManager(mock(MigrationStatusManager.class));
        reader.setInvalidateChars(Collections.emptyList());
        reader.setOneNewRecord(
                new RecordExportedListener() {
                    @Override
                    public void processRecords(String tableName, List<Record> records) {}

                    @Override
                    public void startExportTable(String tableName) {}

                    @Override
                    public void endExportTable(String tableName) {}

                    @Override
                    public void processRecords(SourceEntryTableConfig table, List<Record> records) {
                        events.add("rows " + table.getName());
                    }

                    @Override
                    public void endExportTable(SourceEntryTableConfig table) {
                        events.add("end " + table.getName());
                    }
                });

        SAXParserFactory.newInstance()
                .newSAXParser()
                .parse(new InputSource(new StringReader(xml)), reader);

        assertThat(events).isEmpty();
        assertThat(queued).hasSize(1);
        queued.get(0).run();
        assertThat(events).containsExactly("rows shared", "end shared");
    }

    private static SourceEntryTableConfig sourceTable(String owner, String name) {
        SourceEntryTableConfig table = new SourceEntryTableConfig();
        table.setOwner(owner);
        table.setName(name);
        table.setMigrateData(true);
        return table;
    }

    private static Attributes named(String name) {
        AttributesImpl attributes = new AttributesImpl();
        attributes.addAttribute("", "name", "name", "CDATA", name);
        return attributes;
    }

    private static PerformMYSQLXMLDataReader noOpReader(MigrationConfiguration config) {
        PerformMYSQLXMLDataReader reader = new PerformMYSQLXMLDataReader();
        reader.setConfig(config);
        reader.setOneNewRecord(
                new RecordExportedListener() {
                    @Override
                    public void processRecords(String tableName, List<Record> records) {}

                    @Override
                    public void startExportTable(String tableName) {}

                    @Override
                    public void endExportTable(String tableName) {}
                });
        return reader;
    }
}
