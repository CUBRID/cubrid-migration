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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cubrid.cubridmigration.core.dbobject.Record;
import com.cubrid.cubridmigration.core.engine.IMigrationEventHandler;
import com.cubrid.cubridmigration.core.engine.MigrationContext;
import com.cubrid.cubridmigration.core.engine.MigrationStatusManager;
import com.cubrid.cubridmigration.core.engine.RecordExportedListener;
import com.cubrid.cubridmigration.core.engine.config.SourceEntryTableConfig;
import com.cubrid.cubridmigration.core.engine.executors.IRunnableExecutor;
import com.cubrid.cubridmigration.core.engine.exporter.IMigrationExporter;
import com.cubrid.cubridmigration.core.engine.task.ImportTask;
import com.cubrid.cubridmigration.core.engine.task.MigrationTaskFactory;

import org.junit.jupiter.api.Test;

import java.util.List;

class XMLRecordExportTaskTest {
    @Test
    void exportRecords_tracksCountAndCompletionUnderSourceOwner() {
        MigrationContext context = mock(MigrationContext.class);
        MigrationStatusManager statusManager = mock(MigrationStatusManager.class);
        IRunnableExecutor importExecutor = mock(IRunnableExecutor.class);
        when(context.getStatusMgr()).thenReturn(statusManager);
        when(context.getImportRecordExecutor()).thenReturn(importExecutor);

        SourceEntryTableConfig table = new SourceEntryTableConfig();
        table.setOwner("DB1");
        table.setName("shared");
        table.setMigrateData(true);
        List<Record> records = List.of(new Record(), new Record());

        IMigrationExporter exporter = mock(IMigrationExporter.class);
        doAnswer(
                        invocation -> {
                            RecordExportedListener listener =
                                    invocation.getArgument(0, RecordExportedListener.class);
                            listener.processRecords(table, records);
                            listener.endExportTable(table);
                            return null;
                        })
                .when(exporter)
                .exportAllRecords(any());

        MigrationTaskFactory taskFactory = mock(MigrationTaskFactory.class);
        when(taskFactory.createImportRecordsTask(table, records))
                .thenReturn(mock(ImportTask.class));

        XMLRecordExportTask task = new XMLRecordExportTask(context);
        task.setMigrationExporter(exporter);
        task.setMigrationEventHandler(mock(IMigrationEventHandler.class));
        task.setImportTaskExecutor(importExecutor);
        task.setTaskFactory(taskFactory);

        task.run();

        verify(statusManager).addExpCount("DB1", "shared", records.size());
        verify(statusManager).setExpFinished("DB1", "shared");
    }
}
