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

import com.cubrid.cubridmigration.core.dbobject.Record;
import com.cubrid.cubridmigration.core.engine.RecordExportedListener;
import com.cubrid.cubridmigration.core.engine.config.MigrationConfiguration;
import com.cubrid.cubridmigration.mysql.meta.MySQLXMLSchemaParser;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import javax.xml.parsers.SAXParserFactory;

@DisplayName("XMLDataParsingTask")
class XMLDataParsingTaskTest {
    @Test
    @DisplayName("rows use the selected database's column type")
    void convertsRowsUsingTheirOwnTableMetadata() throws Exception {
        String xml =
                "<mysqldump><database name='DB1'><table_structure name='shared'>"
                        + "<field Field='col3' Type='datetime' Null='YES'/></table_structure>"
                        + "</database><database name='DB2'><table_structure name='shared'>"
                        + "<field Field='col3' Type='text' Null='YES'/></table_structure>"
                        + "</database></mysqldump>";
        MySQLXMLSchemaParser parser = new MySQLXMLSchemaParser();
        SAXParserFactory.newInstance()
                .newSAXParser()
                .parse(new InputSource(new StringReader(xml)), parser);
        MigrationConfiguration config = new MigrationConfiguration();
        config.setSourceType("xml");
        config.setSrcCatalog(parser.getCatalog(), true);

        List<Record> exported = new ArrayList<>();
        RecordExportedListener listener =
                new RecordExportedListener() {
                    @Override
                    public void processRecords(String tableName, List<Record> records) {
                        assertThat(tableName).isEqualTo("shared");
                        exported.addAll(records);
                    }

                    @Override
                    public void startExportTable(String tableName) {}

                    @Override
                    public void endExportTable(String tableName) {}
                };
        String value = "2026-01-01 10:00:00";
        List<List<String[]>> rows =
                Collections.singletonList(Collections.singletonList(new String[] {"col3", value}));
        for (String owner : new String[] {"DB1", "DB2"}) {
            new XMLDataParsingTask(
                            config, listener, config.getExpEntryTableCfg(owner, "shared"), rows)
                    .run();
        }

        assertThat(exported).hasSize(2);
        assertThat(exported.get(0).getColumnValueMap().get("col3")).isInstanceOf(Timestamp.class);
        assertThat(exported.get(1).getColumnValueMap()).containsEntry("col3", value);
    }
}
