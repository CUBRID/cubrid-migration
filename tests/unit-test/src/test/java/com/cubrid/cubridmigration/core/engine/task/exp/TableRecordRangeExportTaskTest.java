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
package com.cubrid.cubridmigration.core.engine.task.exp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cubrid.cubridmigration.core.dbobject.Record;
import com.cubrid.cubridmigration.core.engine.IMigrationEventHandler;
import com.cubrid.cubridmigration.core.engine.MigrationContext;
import com.cubrid.cubridmigration.core.engine.MigrationStatusManager;
import com.cubrid.cubridmigration.core.engine.RecordExportedListener;
import com.cubrid.cubridmigration.core.engine.config.SourceEntryTableConfig;
import com.cubrid.cubridmigration.core.engine.config.SourceTableConfig;
import com.cubrid.cubridmigration.core.engine.executors.IRunnableExecutor;
import com.cubrid.cubridmigration.core.engine.exporter.impl.JDBCExporter;
import com.cubrid.cubridmigration.core.engine.task.ITableKeyedTask;
import com.cubrid.cubridmigration.core.engine.task.MigrationTaskFactory;
import com.cubrid.cubridmigration.core.engine.task.imp.RecordImportTask;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Covers how the ranges of a split table share one import queue: every batch is submitted under the
 * table's key, and the range that finishes last - and only that one - releases the queue under the
 * same key. Which range is last is decided by the real {@link MigrationStatusManager}.
 */
@DisplayName("TableRecordRangeExportTask")
class TableRecordRangeExportTaskTest {

    @Test
    @DisplayName("a batch of a range is submitted under its table key, so the ranges share a queue")
    void executeExportTask_batch_isSubmittedUnderTheTableKey() {
        Fixture fixture = new Fixture("HR", 2);

        fixture.rangeTask("ID < 100").executeExportTask();

        assertThat(fixture.submittedKeys()).containsExactly("HR.orders");
    }

    @Test
    @DisplayName("a range that is not the last to finish leaves the table's queue open")
    void executeExportTask_notLastRange_keepsTheQueue() {
        Fixture fixture = new Fixture("HR", 2);

        fixture.rangeTask("ID < 100").executeExportTask();

        verify(fixture.importExecutor, never()).releaseKey(any());
    }

    @Test
    @DisplayName("the last range to finish releases the table's queue, once")
    void executeExportTask_lastRange_releasesTheTableQueue() {
        Fixture fixture = new Fixture("HR", 2);

        fixture.rangeTask("ID < 100").executeExportTask();
        fixture.rangeTask("ID >= 100").executeExportTask();

        verify(fixture.importExecutor).releaseKey("HR.orders");
    }

    @Test
    @DisplayName("a table without an owner releases the same key its batches were submitted under")
    void executeExportTask_tableWithoutOwner_releasesTheKeyItSubmittedUnder() {
        Fixture fixture = new Fixture(null, 1);

        fixture.rangeTask("ID < 100").executeExportTask();

        assertThat(fixture.submittedKeys()).containsExactly("orders");
        verify(fixture.importExecutor).releaseKey("orders");
    }

    /**
     * One split table registered with its range count, and range tasks whose exporter hands over
     * one batch and then ends the range. The factory builds the real {@link RecordImportTask}, so
     * the key the executor sees is the production one; the decorator the real factory adds around
     * it passes that key on unchanged (see {@code ImportDataTaskDecoratorTest}).
     */
    private static final class Fixture {
        final IRunnableExecutor importExecutor = mock(IRunnableExecutor.class);
        final MigrationTaskFactory taskFactory = mock(MigrationTaskFactory.class);
        final MigrationContext context = mock(MigrationContext.class);
        final SourceEntryTableConfig table = new SourceEntryTableConfig();

        Fixture(String owner, int ranges) {
            table.setOwner(owner);
            table.setName("orders");

            MigrationStatusManager statusMgr = new MigrationStatusManager();
            statusMgr.registerExportRangeCount(owner, "orders", ranges);
            when(context.getStatusMgr()).thenReturn(statusMgr);
            when(context.getImportRecordExecutor()).thenReturn(importExecutor);

            when(taskFactory.createImportRecordsTask(any(), anyList(), anyBoolean()))
                    .thenAnswer(
                            inv ->
                                    new RecordImportTask(
                                            inv.getArgument(0),
                                            inv.getArgument(1),
                                            inv.<Boolean>getArgument(2)));
            when(taskFactory.createImportRecordsTask(any(), anyList()))
                    .thenAnswer(
                            inv -> new RecordImportTask(inv.getArgument(0), inv.getArgument(1)));
        }

        TableRecordRangeExportTask rangeTask(String rangeCondition) {
            JDBCExporter exporter = mock(JDBCExporter.class);
            doAnswer(
                            inv -> {
                                RecordExportedListener listener = inv.getArgument(2);
                                listener.startExportTable("orders");
                                listener.processRecords(
                                        "orders", Collections.singletonList(new Record()));
                                listener.endExportTable("orders");
                                return null;
                            })
                    .when(exporter)
                    .exportTableRecords(
                            any(SourceTableConfig.class),
                            anyString(),
                            any(RecordExportedListener.class));

            TableRecordRangeExportTask task =
                    new TableRecordRangeExportTask(context, table, rangeCondition);
            task.setMigrationExporter(exporter);
            task.setMigrationEventHandler(mock(IMigrationEventHandler.class));
            task.setTaskFactory(taskFactory);
            return task;
        }

        List<String> submittedKeys() {
            ArgumentCaptor<Runnable> submitted = ArgumentCaptor.forClass(Runnable.class);
            verify(importExecutor, atLeastOnce()).execute(submitted.capture());
            return submitted.getAllValues().stream()
                    .map(task -> ((ITableKeyedTask) task).getTableKey())
                    .collect(Collectors.toList());
        }
    }
}
