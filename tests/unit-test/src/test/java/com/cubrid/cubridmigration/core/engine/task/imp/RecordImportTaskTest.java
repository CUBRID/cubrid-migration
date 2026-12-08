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
package com.cubrid.cubridmigration.core.engine.task.imp;

import static org.assertj.core.api.Assertions.assertThat;

import com.cubrid.cubridmigration.core.dbobject.Record;
import com.cubrid.cubridmigration.core.engine.config.SourceEntryTableConfig;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

/** Covers which {@link RecordImportTask}s are keyed by their table, i.e. share an import queue. */
@DisplayName("RecordImportTask")
class RecordImportTaskTest {

    private static final List<Record> NO_RECORDS = Collections.emptyList();

    @Test
    @DisplayName("a range of a split table is keyed by its table, so its ranges share one queue")
    void getTableKey_tableKeyed_returnsOwnerDotName() {
        RecordImportTask task = new RecordImportTask(table("HR", "orders"), NO_RECORDS, true);

        assertThat(task.getTableKey()).isEqualTo("HR.orders");
    }

    @Test
    @DisplayName("a table that is not split has no key, so it keeps the per-export-thread queue")
    void getTableKey_notTableKeyed_returnsNull() {
        RecordImportTask task = new RecordImportTask(table("HR", "orders"), NO_RECORDS);

        assertThat(task.getTableKey()).isNull();
    }

    @Test
    @DisplayName("a split table of a source without schemas is keyed by its name alone")
    void getTableKey_tableKeyedWithoutOwner_returnsName() {
        RecordImportTask task = new RecordImportTask(table(null, "orders"), NO_RECORDS, true);

        assertThat(task.getTableKey()).isEqualTo("orders");
    }

    private static SourceEntryTableConfig table(String owner, String name) {
        SourceEntryTableConfig table = new SourceEntryTableConfig();
        table.setOwner(owner);
        table.setName(name);
        return table;
    }
}
