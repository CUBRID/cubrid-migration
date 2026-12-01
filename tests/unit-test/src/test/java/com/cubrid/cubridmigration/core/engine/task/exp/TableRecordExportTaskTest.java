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
import com.cubrid.cubridmigration.core.engine.exporter.IMigrationExporter;
import com.cubrid.cubridmigration.core.engine.task.ITableKeyedTask;
import com.cubrid.cubridmigration.core.engine.task.MigrationTaskFactory;
import com.cubrid.cubridmigration.core.engine.task.imp.RecordImportTask;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Collections;

/**
 * Covers that a table exported by one task, i.e. one that is not split, keeps the per-export-thread
 * import queue: its batches carry no table key, and finishing the table releases nothing. Keying
 * these too would give every table a queue of its own, with no bound on their number.
 */
@DisplayName("TableRecordExportTask")
class TableRecordExportTaskTest {

    private IRunnableExecutor importExecutor;
    private TableRecordExportTask task;

    @BeforeEach
    void setUp() {
        SourceEntryTableConfig table = new SourceEntryTableConfig();
        table.setOwner("HR");
        table.setName("orders");

        importExecutor = mock(IRunnableExecutor.class);
        MigrationContext context = mock(MigrationContext.class);
        when(context.getStatusMgr()).thenReturn(new MigrationStatusManager());
        when(context.getImportRecordExecutor()).thenReturn(importExecutor);

        // The factory builds the real RecordImportTask, so the key the executor sees is the
        // production one, whichever overload the task calls.
        MigrationTaskFactory taskFactory = mock(MigrationTaskFactory.class);
        when(taskFactory.createImportRecordsTask(any(), anyList(), anyBoolean()))
                .thenAnswer(
                        inv ->
                                new RecordImportTask(
                                        inv.getArgument(0),
                                        inv.getArgument(1),
                                        inv.<Boolean>getArgument(2)));
        when(taskFactory.createImportRecordsTask(any(), anyList()))
                .thenAnswer(inv -> new RecordImportTask(inv.getArgument(0), inv.getArgument(1)));

        IMigrationExporter exporter = mock(IMigrationExporter.class);
        doAnswer(
                        inv -> {
                            RecordExportedListener listener = inv.getArgument(1);
                            listener.startExportTable("orders");
                            listener.processRecords(
                                    "orders", Collections.singletonList(new Record()));
                            listener.endExportTable("orders");
                            return null;
                        })
                .when(exporter)
                .exportTableRecords(
                        any(SourceTableConfig.class), any(RecordExportedListener.class));

        task = new TableRecordExportTask(context, table);
        task.setMigrationExporter(exporter);
        task.setMigrationEventHandler(mock(IMigrationEventHandler.class));
        task.setTaskFactory(taskFactory);
    }

    @Test
    @DisplayName("a batch carries no table key, so it keeps the per-export-thread queue")
    void executeExportTask_batch_isSubmittedWithoutATableKey() {
        task.executeExportTask();

        ArgumentCaptor<Runnable> submitted = ArgumentCaptor.forClass(Runnable.class);
        verify(importExecutor).execute(submitted.capture());
        assertThat(((ITableKeyedTask) submitted.getValue()).getTableKey()).isNull();
    }

    @Test
    @DisplayName("finishing the table releases no queue, since none was created for it")
    void executeExportTask_tableFinished_releasesNothing() {
        task.executeExportTask();

        verify(importExecutor, never()).releaseKey(any());
    }
}
