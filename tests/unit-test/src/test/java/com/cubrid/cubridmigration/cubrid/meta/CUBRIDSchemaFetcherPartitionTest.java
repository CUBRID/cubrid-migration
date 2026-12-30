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
package com.cubrid.cubridmigration.cubrid.meta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cubrid.cubridmigration.core.dbobject.Catalog;
import com.cubrid.cubridmigration.core.dbobject.Column;
import com.cubrid.cubridmigration.core.dbobject.PartitionInfo;
import com.cubrid.cubridmigration.core.dbobject.Schema;
import com.cubrid.cubridmigration.core.dbobject.Table;
import com.cubrid.cubridmigration.core.dbtype.DatabaseType;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

@DisplayName("CUBRIDSchemaFetcher partition metadata")
class CUBRIDSchemaFetcherPartitionTest {

    private static final String TODO_SCHEMA_NAME = "TEST_SCHEMA";
    private static final String TODO_OTHER_SCHEMA_NAME = "OTHER_SCHEMA";
    private static final String TODO_TABLE_NAME = "tbl1";
    private static final String TODO_COLUMN_NAME = "col1";
    private static final String TODO_COLUMN_TYPE = "INTEGER";
    private static final String TODO_PARTITION_NAME = "UNDER_2000";
    private static final String TODO_PARTITION_METHOD = "RANGE";
    private static final String TODO_PARTITION_EXPR = "col1";

    @Test
    @DisplayName(
            "buildPartitions() scopes the db_partition query by owner_name on CUBRID 11.2+"
                    + " (user-schema support)")
    void buildPartitions_scopesQueryByOwnerName_whenUserSchemaSupported() throws Exception {
        CUBRIDSchemaFetcher fetcher = new CUBRIDSchemaFetcher();
        Catalog catalog = createCatalog();
        Schema schema = createSchema(TODO_SCHEMA_NAME);
        catalog.addSchema(schema);

        Connection conn = mockConnection(11, 2);
        PreparedStatement stmt = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(conn.prepareStatement(sqlCaptor.capture())).thenReturn(stmt);
        when(stmt.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(false);

        fetcher.buildPartitions(conn, catalog, schema, null);

        assertAll(
                () -> assertThat(sqlCaptor.getValue()).contains("owner_name"),
                () ->
                        assertThat(sqlCaptor.getValue())
                                .endsWith(" ORDER BY p.class_name, p.partition_values"),
                () -> verify(stmt).setString(1, TODO_SCHEMA_NAME));
    }

    @Test
    @DisplayName(
            "buildPartitions() does not scope or bind owner_name on CUBRID versions before 11.2"
                    + " (no user-schema concept)")
    void buildPartitions_doesNotBindOwnerName_whenUserSchemaNotSupported() throws Exception {
        CUBRIDSchemaFetcher fetcher = new CUBRIDSchemaFetcher();
        Catalog catalog = createCatalog();
        Schema schema = createSchema(TODO_SCHEMA_NAME);
        catalog.addSchema(schema);

        Connection conn = mockConnection(10, 1);
        PreparedStatement stmt = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        ArgumentCaptor<String> sqlCaptor = ArgumentCaptor.forClass(String.class);
        when(conn.prepareStatement(sqlCaptor.capture())).thenReturn(stmt);
        when(stmt.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(false);

        fetcher.buildPartitions(conn, catalog, schema, null);

        assertAll(
                () -> assertThat(sqlCaptor.getValue()).doesNotContain("owner_name"),
                () ->
                        assertThat(sqlCaptor.getValue())
                                .endsWith(" ORDER BY class_name, partition_values"),
                () -> verify(stmt, never()).setString(anyInt(), anyString()));
    }

    @Test
    @DisplayName("buildPartitions() maps db_partition rows to table PartitionInfo")
    void buildPartitions_mapsDbPartitionRowsToTablePartitionInfo() throws Exception {
        CUBRIDSchemaFetcher fetcher = new CUBRIDSchemaFetcher();
        Catalog catalog = createCatalog();
        Schema schema = createSchema(TODO_SCHEMA_NAME);
        Table table = createTable(TODO_TABLE_NAME, TODO_COLUMN_NAME, TODO_COLUMN_TYPE);
        catalog.addSchema(schema);
        schema.addTable(table);

        Connection conn = mockConnection(11, 2);
        PreparedStatement stmt = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(conn.prepareStatement(anyString())).thenReturn(stmt);
        when(stmt.executeQuery()).thenReturn(rs);
        stubPartitionRow(rs, TODO_TABLE_NAME);

        fetcher.buildPartitions(conn, catalog, schema, null);

        PartitionInfo partitionInfo = table.getPartitionInfo();

        assertAll(
                () -> assertThat(partitionInfo).isNotNull(),
                () ->
                        assertThat(partitionInfo.getPartitionMethod())
                                .isEqualTo(TODO_PARTITION_METHOD),
                () -> assertThat(partitionInfo.getPartitionExp()).isEqualTo(TODO_PARTITION_EXPR),
                () ->
                        assertThat(partitionInfo.getPartitionColumns())
                                .extracting(Column::getName)
                                .containsExactly(TODO_COLUMN_NAME),
                () -> assertThat(partitionInfo.getPartitionCount()).isEqualTo(1),
                () -> assertThat(partitionInfo.getPartitions()).hasSize(1),
                () ->
                        assertThat(partitionInfo.getPartitions().get(0).getPartitionName())
                                .isEqualTo(TODO_PARTITION_NAME),
                () ->
                        assertThat(partitionInfo.getPartitions().get(0).getPartitionDesc())
                                .isEqualTo("2000"),
                () -> assertThat(partitionInfo.getDDL()).contains("PARTITION BY RANGE"));
    }

    @Test
    @DisplayName(
            "buildPartitions() resolves the table within the schema being built, even when"
                    + " another schema has a table with the same name (regression guard)")
    void buildPartitions_doesNotLeakPartitionInfoAcrossSchemas_whenTableNameIsDuplicated()
            throws Exception {
        CUBRIDSchemaFetcher fetcher = new CUBRIDSchemaFetcher();
        Catalog catalog = createCatalog();
        Schema schema = createSchema(TODO_SCHEMA_NAME);
        Schema otherSchema = createSchema(TODO_OTHER_SCHEMA_NAME);
        Table table = createTable(TODO_TABLE_NAME, TODO_COLUMN_NAME, TODO_COLUMN_TYPE);
        Table sameNamedTableInOtherSchema =
                createTable(TODO_TABLE_NAME, TODO_COLUMN_NAME, TODO_COLUMN_TYPE);
        catalog.addSchema(schema);
        catalog.addSchema(otherSchema);
        schema.addTable(table);
        otherSchema.addTable(sameNamedTableInOtherSchema);

        Connection conn = mockConnection(11, 2);
        PreparedStatement stmt = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(conn.prepareStatement(anyString())).thenReturn(stmt);
        when(stmt.executeQuery()).thenReturn(rs);
        stubPartitionRow(rs, TODO_TABLE_NAME);

        fetcher.buildPartitions(conn, catalog, schema, null);

        assertAll(
                () -> assertThat(table.getPartitionInfo()).isNotNull(),
                () -> assertThat(sameNamedTableInOtherSchema.getPartitionInfo()).isNull());
    }

    @Test
    @DisplayName("buildPartitions() quotes character LIST values in the partition DDL")
    void buildPartitions_quotesCharacterListValuesInDdl() throws Exception {
        CUBRIDSchemaFetcher fetcher = new CUBRIDSchemaFetcher();
        Catalog catalog = createCatalog();
        Schema schema = createSchema(TODO_SCHEMA_NAME);
        Table table = createTable(TODO_TABLE_NAME, TODO_COLUMN_NAME, "VARCHAR");
        catalog.addSchema(schema);
        schema.addTable(table);

        Connection conn = mockConnection(11, 2);
        PreparedStatement stmt = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(conn.prepareStatement(anyString())).thenReturn(stmt);
        when(stmt.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true, true, false);
        when(rs.getString("class_name")).thenReturn(TODO_TABLE_NAME);
        when(rs.getString("partition_type")).thenReturn("LIST");
        when(rs.getString("partition_expr")).thenReturn(TODO_PARTITION_EXPR);
        when(rs.getObject("partition_values"))
                // Cast: an Object[] argument would otherwise be spread as thenReturn's varargs.
                .thenReturn(
                        (Object) new Object[] {"E", "NE"}, (Object) new Object[] {"W", "O'B,1"});
        when(rs.getString("partition_name")).thenReturn("p_east", "p_west");

        fetcher.buildPartitions(conn, catalog, schema, null);

        PartitionInfo partitionInfo = table.getPartitionInfo();

        assertAll(
                () ->
                        assertThat(partitionInfo.getPartitions().get(0).getPartitionDesc())
                                .isEqualTo("'E','NE'"),
                () ->
                        assertThat(partitionInfo.getPartitions().get(1).getPartitionDesc())
                                .isEqualTo("'W','O''B,1'"),
                () ->
                        assertThat(partitionInfo.getDDL())
                                .contains("PARTITION p_east VALUES IN ('E','NE')")
                                .contains("PARTITION p_west VALUES IN ('W','O''B,1')"));
    }

    @Test
    @DisplayName("buildPartitions() keeps numeric LIST values unquoted")
    void buildPartitions_keepsNumericListValuesUnquoted() throws Exception {
        CUBRIDSchemaFetcher fetcher = new CUBRIDSchemaFetcher();
        Catalog catalog = createCatalog();
        Schema schema = createSchema(TODO_SCHEMA_NAME);
        Table table = createTable(TODO_TABLE_NAME, TODO_COLUMN_NAME, TODO_COLUMN_TYPE);
        catalog.addSchema(schema);
        schema.addTable(table);

        Connection conn = mockConnection(11, 2);
        PreparedStatement stmt = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(conn.prepareStatement(anyString())).thenReturn(stmt);
        when(stmt.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true, false);
        when(rs.getString("class_name")).thenReturn(TODO_TABLE_NAME);
        when(rs.getString("partition_type")).thenReturn("LIST");
        when(rs.getString("partition_expr")).thenReturn(TODO_PARTITION_EXPR);
        when(rs.getObject("partition_values")).thenReturn(new Object[] {1, 2, 3});
        when(rs.getString("partition_name")).thenReturn("p_low");

        fetcher.buildPartitions(conn, catalog, schema, null);

        assertThat(table.getPartitionInfo().getDDL()).contains("PARTITION p_low VALUES IN (1,2,3)");
    }

    @Test
    @DisplayName("buildPartitions() quotes character and date RANGE bounds, MAXVALUE stays bare")
    void buildPartitions_quotesCharacterAndDateRangeBounds() throws Exception {
        CUBRIDSchemaFetcher fetcher = new CUBRIDSchemaFetcher();
        Catalog catalog = createCatalog();
        Schema schema = createSchema(TODO_SCHEMA_NAME);
        Table table = createTable(TODO_TABLE_NAME, TODO_COLUMN_NAME, "VARCHAR");
        catalog.addSchema(schema);
        schema.addTable(table);

        Connection conn = mockConnection(11, 2);
        PreparedStatement stmt = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);
        when(conn.prepareStatement(anyString())).thenReturn(stmt);
        when(stmt.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(true, true, true, false);
        when(rs.getString("class_name")).thenReturn(TODO_TABLE_NAME);
        when(rs.getString("partition_type")).thenReturn("RANGE");
        when(rs.getString("partition_expr")).thenReturn(TODO_PARTITION_EXPR);
        // Cast: an Object[] argument would otherwise be spread as thenReturn's varargs.
        when(rs.getObject("partition_values"))
                .thenReturn(
                        (Object) new Object[] {null, "M"},
                        (Object) new Object[] {"M", java.sql.Date.valueOf("2025-01-01")},
                        (Object) new Object[] {java.sql.Date.valueOf("2025-01-01"), null});
        when(rs.getString("partition_name")).thenReturn("p_a", "p_b", "p_max");

        fetcher.buildPartitions(conn, catalog, schema, null);

        PartitionInfo partitionInfo = table.getPartitionInfo();

        assertAll(
                () ->
                        assertThat(partitionInfo.getPartitions().get(0).getPartitionDesc())
                                .isEqualTo("'M'"),
                () ->
                        assertThat(partitionInfo.getPartitions().get(1).getPartitionDesc())
                                .isEqualTo("'2025-01-01'"),
                () ->
                        assertThat(partitionInfo.getPartitions().get(2).getPartitionDesc())
                                .isEqualTo("MAXVALUE"),
                () ->
                        assertThat(partitionInfo.getDDL())
                                .contains("PARTITION \"p_a\" VALUES LESS THAN ('M')")
                                .contains("PARTITION \"p_max\" VALUES LESS THAN MAXVALUE"));
    }

    @Test
    @DisplayName("toPartitionValueLiteral() quotes strings and date/time values, not numbers")
    void toPartitionValueLiteral_quotesOnlyCharacterAndTemporalValues() {
        assertAll(
                () -> assertThat(CUBRIDSchemaFetcher.toPartitionValueLiteral("E")).isEqualTo("'E'"),
                () ->
                        assertThat(CUBRIDSchemaFetcher.toPartitionValueLiteral("it's"))
                                .isEqualTo("'it''s'"),
                () ->
                        assertThat(
                                        CUBRIDSchemaFetcher.toPartitionValueLiteral(
                                                java.sql.Date.valueOf("2025-01-01")))
                                .isEqualTo("'2025-01-01'"),
                () -> assertThat(CUBRIDSchemaFetcher.toPartitionValueLiteral(7)).isEqualTo("7"),
                () ->
                        assertThat(
                                        CUBRIDSchemaFetcher.toPartitionValueLiteral(
                                                new java.math.BigDecimal("1.50")))
                                .isEqualTo("1.50"),
                () ->
                        assertThat(CUBRIDSchemaFetcher.toPartitionValueLiteral(null))
                                .isEqualTo("null"));
    }

    private static void stubPartitionRow(ResultSet rs, String tableName) throws Exception {
        when(rs.next()).thenReturn(true, false);
        when(rs.getString("class_name")).thenReturn(tableName);
        when(rs.getString("partition_type")).thenReturn(TODO_PARTITION_METHOD);
        when(rs.getString("partition_expr")).thenReturn(TODO_PARTITION_EXPR);
        when(rs.getObject("partition_values")).thenReturn(new Object[] {0, 2000});
        when(rs.getString("partition_name")).thenReturn(TODO_PARTITION_NAME);
    }

    private static Connection mockConnection(int majorVersion, int minorVersion) throws Exception {
        Connection conn = mock(Connection.class);
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);
        when(metaData.getDatabaseMajorVersion()).thenReturn(majorVersion);
        when(metaData.getDatabaseMinorVersion()).thenReturn(minorVersion);
        when(conn.getMetaData()).thenReturn(metaData);
        return conn;
    }

    private static Catalog createCatalog() {
        Catalog catalog = new Catalog();
        catalog.setName("TODO_CATALOG");
        catalog.setDatabaseType(DatabaseType.CUBRID);
        return catalog;
    }

    private static Schema createSchema(String schemaName) {
        Schema schema = new Schema();
        schema.setName(schemaName);
        return schema;
    }

    private static Table createTable(String tableName, String columnName, String columnType) {
        Table table = new Table();
        table.setName(tableName);

        Column column = new Column();
        column.setName(columnName);
        column.setDataType(columnType);
        table.addColumn(column);

        return table;
    }
}
