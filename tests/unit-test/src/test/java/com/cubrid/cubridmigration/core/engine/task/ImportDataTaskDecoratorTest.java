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
package com.cubrid.cubridmigration.core.engine.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.cubrid.cubridmigration.core.dbobject.Record;
import com.cubrid.cubridmigration.core.engine.MigrationContext;
import com.cubrid.cubridmigration.core.engine.config.SourceEntryTableConfig;
import com.cubrid.cubridmigration.core.engine.task.imp.RecordImportTask;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;

/**
 * Covers that {@link ImportDataTaskDecorator}, which wraps every record import task the factory
 * builds, hands the wrapped task's table key (or its absence) to the executor unchanged.
 */
@DisplayName("ImportDataTaskDecorator")
class ImportDataTaskDecoratorTest {

    @Test
    @DisplayName("a table-keyed record task keeps its table key through the decorator")
    void getTableKey_tableKeyedRecordTask_returnsItsKey() {
        ImportDataTaskDecorator decorator = decorate(recordTask(true));

        assertThat(decorator.getTableKey()).isEqualTo("HR.orders");
    }

    @Test
    @DisplayName("a record task without a key stays without one through the decorator")
    void getTableKey_unkeyedRecordTask_returnsNull() {
        ImportDataTaskDecorator decorator = decorate(recordTask(false));

        assertThat(decorator.getTableKey()).isNull();
    }

    private static ImportDataTaskDecorator decorate(ImportTask task) {
        return new ImportDataTaskDecorator(mock(MigrationContext.class), task);
    }

    private static RecordImportTask recordTask(boolean tableKeyed) {
        SourceEntryTableConfig table = new SourceEntryTableConfig();
        table.setOwner("HR");
        table.setName("orders");
        return new RecordImportTask(table, Collections.<Record>emptyList(), tableKeyed);
    }
}
