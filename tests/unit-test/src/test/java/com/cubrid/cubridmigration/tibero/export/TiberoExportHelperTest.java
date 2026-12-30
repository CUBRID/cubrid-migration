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
package com.cubrid.cubridmigration.tibero.export;

import static org.assertj.core.api.Assertions.assertThat;

import com.cubrid.cubridmigration.core.dbtype.DatabaseType;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

@DisplayName("TiberoExportHelper")
class TiberoExportHelperTest {

    private static final TiberoExportHelper HELPER = new TiberoExportHelper();

    @Nested
    @DisplayName("getDBType()")
    class GetDBType {

        @Test
        @DisplayName("returns DatabaseType.TIBERO")
        void returnsTypeTibero() {
            assertThat(HELPER.getDBType()).isEqualTo(DatabaseType.TIBERO);
        }
    }

    @Nested
    @DisplayName("getPagedSelectSQL()")
    class GetPagedSelectSQL {

        @ParameterizedTest(name = "[{index}] rows={1}, exported={2} -> unchanged")
        @DisplayName("the statement comes back unpaged whatever the page arguments are")
        @CsvSource({
            "SELECT * FROM EMP,                                  100,    0",
            "SELECT * FROM EMP,                                  100,  100",
            "SELECT * FROM EMP,                                    1,    0",
            "SELECT \"ID\" FROM \"MAIN_USER\".\"T\" WHERE (\"ID\" < 25001), 1000, 8000",
        })
        void anyPage_returnsTheStatementUnchanged(String sql, long rows, long exported) {
            // A ROWNUM window over a query without ORDER BY is not deterministic: each page is a
            // separate execution and may order the rows differently, so pages overlap and leave
            // gaps while the run still reports success. The statement is therefore read once.
            assertThat(HELPER.getPagedSelectSQL(sql, rows, exported, null)).isEqualTo(sql);
        }

        @Test
        @DisplayName("surrounding whitespace -> kept verbatim")
        void paddedSql_keepsWhitespace() {
            assertThat(HELPER.getPagedSelectSQL("  SELECT * FROM EMP  ", 10, 0, null))
                    .isEqualTo("  SELECT * FROM EMP  ");
        }

        @Test
        @DisplayName("no ROWNUM window and no CMT_PAGED_ wrapper is added")
        void anySql_addsNoRownumWindow() {
            assertThat(HELPER.getPagedSelectSQL("SELECT * FROM EMP", 100, 100, null))
                    .doesNotContain("ROWNUM")
                    .doesNotContain("CMT_PAGED_");
        }
    }

    @Nested
    @DisplayName("isPagingSupported()")
    class IsPagingSupported {

        @Test
        @DisplayName("Tibero is read in one statement, not page by page")
        void tibero_returnsFalse() {
            assertThat(HELPER.isPagingSupported()).isFalse();
        }
    }
}
