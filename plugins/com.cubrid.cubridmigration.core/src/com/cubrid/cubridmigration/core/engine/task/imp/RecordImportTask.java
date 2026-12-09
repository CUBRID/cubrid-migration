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
package com.cubrid.cubridmigration.core.engine.task.imp;

import com.cubrid.cubridmigration.core.dbobject.Record;
import com.cubrid.cubridmigration.core.engine.config.SourceTableConfig;
import com.cubrid.cubridmigration.core.engine.task.ITableKeyedTask;
import com.cubrid.cubridmigration.core.engine.task.ImportTask;

import java.util.ArrayList;
import java.util.List;

/**
 * RecordImportTask responses to import records.
 *
 * @author Kevin Cao
 * @version 1.0 - 2011-8-5 created by Kevin Cao
 */
public class RecordImportTask extends ImportTask implements ITableKeyedTask {

    private final SourceTableConfig table;
    private final List<Record> records;
    private final boolean tableKeyed;

    /**
     * A task for a table exported by one thread: it keeps the executor's per-export-thread queue.
     *
     * @param table the table the records belong to
     * @param records the records to import
     */
    public RecordImportTask(SourceTableConfig table, List<Record> records) {
        this(table, records, false);
    }

    /**
     * @param table the table the records belong to
     * @param records the records to import
     * @param tableKeyed true for a range of a split table, so every range of the table shares one
     *     import queue (see {@link ITableKeyedTask}); the range export that passes true must also
     *     release that queue once the table's last range is done
     */
    public RecordImportTask(SourceTableConfig table, List<Record> records, boolean tableKeyed) {
        this.table = table;
        this.records = new ArrayList<Record>(records);
        this.tableKeyed = tableKeyed;
    }

    /** Execute import operation */
    protected void executeImport() {
        importer.importRecords(table, records);
    }

    /**
     * Only split tables share one queue across their range threads; any other table keeps the
     * original per-export-thread queue, and with it the bound of one queue per export thread.
     *
     * @return the table key for a range of a split table, otherwise {@code null}
     */
    @Override
    public String getTableKey() {
        return tableKeyed ? ITableKeyedTask.tableKey(table.getOwner(), table.getName()) : null;
    }
}
