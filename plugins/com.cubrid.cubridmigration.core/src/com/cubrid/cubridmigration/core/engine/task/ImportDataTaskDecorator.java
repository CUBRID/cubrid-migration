/*
 * Copyright (C) 2008 Search Solution Corporation.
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

import com.cubrid.cubridmigration.core.engine.MigrationContext;
import com.cubrid.cubridmigration.core.engine.task.imp.RecordImportTask;

/**
 * ImportDataTaskDecorator is responses for record task count.
 *
 * @author Kevin Cao
 * @version 1.0 - 2011-8-5 created by Kevin Cao
 */
public class ImportDataTaskDecorator extends ImportTask implements ITableKeyedTask {

    private final ImportTask task;
    private final MigrationContext mrManager;

    public ImportDataTaskDecorator(MigrationContext mrManager, ImportTask task) {
        this.mrManager = mrManager;
        this.task = task;
        setImporter(task.importer);
        setMigrationEventHandler(task.eventHandler);
    }

    /** Execute import operation */
    protected void executeImport() {
        try {
            mrManager.getStatusMgr().increaseTotalImportTaskCount();
            task.executeImport();
        } finally {
            mrManager.getStatusMgr().increaseFinishedImportTaskCount();
        }
    }

    /**
     * Delegates to the wrapped task so that, when it is a table-keyed {@link RecordImportTask} (a
     * range of a split table), every export range feeding the same table shares one import queue
     * instead of each claiming its own - see {@link ITableKeyedTask}. Any other task, or a task of
     * a table that is not split, returns {@code null} and keeps the per-thread queue.
     */
    @Override
    public String getTableKey() {
        return (task instanceof ITableKeyedTask) ? ((ITableKeyedTask) task).getTableKey() : null;
    }
}
