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

import com.cubrid.cubridmigration.core.dbobject.FK;
import com.cubrid.cubridmigration.core.dbobject.Function;
import com.cubrid.cubridmigration.core.dbobject.Grant;
import com.cubrid.cubridmigration.core.dbobject.PK;
import com.cubrid.cubridmigration.core.dbobject.PlcsqlFunction;
import com.cubrid.cubridmigration.core.dbobject.PlcsqlProcedure;
import com.cubrid.cubridmigration.core.dbobject.Procedure;
import com.cubrid.cubridmigration.core.dbobject.Record;
import com.cubrid.cubridmigration.core.dbobject.Schema;
import com.cubrid.cubridmigration.core.dbobject.Sequence;
import com.cubrid.cubridmigration.core.dbobject.Synonym;
import com.cubrid.cubridmigration.core.dbobject.Table;
import com.cubrid.cubridmigration.core.dbobject.Trigger;
import com.cubrid.cubridmigration.core.dbobject.View;
import com.cubrid.cubridmigration.core.engine.MigrationContext;
import com.cubrid.cubridmigration.core.engine.config.MigrationConfiguration;
import com.cubrid.cubridmigration.core.engine.config.SourceCSVConfig;
import com.cubrid.cubridmigration.core.engine.config.SourceConfig;
import com.cubrid.cubridmigration.core.engine.config.SourceEntryTableConfig;
import com.cubrid.cubridmigration.core.engine.config.SourceGrantConfig;
import com.cubrid.cubridmigration.core.engine.config.SourcePlcsqlFunctionConfig;
import com.cubrid.cubridmigration.core.engine.config.SourcePlcsqlProcedureConfig;
import com.cubrid.cubridmigration.core.engine.config.SourceSequenceConfig;
import com.cubrid.cubridmigration.core.engine.config.SourceSynonymConfig;
import com.cubrid.cubridmigration.core.engine.config.SourceTableConfig;
import com.cubrid.cubridmigration.core.engine.exporter.IMigrationExporter;
import com.cubrid.cubridmigration.core.engine.importer.IMigrationImporter;
import com.cubrid.cubridmigration.core.engine.task.exp.CSVExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.CSVTableSchemaExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.FKExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.FunctionExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.GrantExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.GrantNoSupportExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.IndexExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.PKExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.PlcsqlFunctionBodyExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.PlcsqlFunctionHeaderExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.PlcsqlProcedureBodyExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.PlcsqlProcedureHeaderExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.ProcedureExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.SQLExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.SequenceExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.SynonymExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.SynonymNoSupportExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.TableRecordExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.TableRecordRangeExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.TableSchemaExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.TriggerExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.ViewAlterExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.ViewSchemaExportTask;
import com.cubrid.cubridmigration.core.engine.task.exp.XMLRecordExportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.AllPlcsqlFunctionDDLTask;
import com.cubrid.cubridmigration.core.engine.task.imp.AllPlcsqlFunctionHeaderDDLTask;
import com.cubrid.cubridmigration.core.engine.task.imp.AllPlcsqlProcedureDDLTask;
import com.cubrid.cubridmigration.core.engine.task.imp.AllPlcsqlProcedureHeaderDDLTask;
import com.cubrid.cubridmigration.core.engine.task.imp.CSVImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.CleanDBTask;
import com.cubrid.cubridmigration.core.engine.task.imp.CreateUserSQLTask;
import com.cubrid.cubridmigration.core.engine.task.imp.ExecuteSQLTask;
import com.cubrid.cubridmigration.core.engine.task.imp.FKImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.FunctionImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.GrantImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.IndexImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.PKImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.PlcsqlFunctionBodyImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.PlcsqlFunctionHeaderImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.PlcsqlFunctionSourceAndDropDDLTask;
import com.cubrid.cubridmigration.core.engine.task.imp.PlcsqlProcedureBodyImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.PlcsqlProcedureHeaderImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.PlcsqlProcedureSourceAndDropDDLTask;
import com.cubrid.cubridmigration.core.engine.task.imp.ProcedureImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.RecordImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.SQLImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.SchemaFileListTask;
import com.cubrid.cubridmigration.core.engine.task.imp.SchemaImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.SequenceImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.SynonymImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.TableSchemaImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.TriggerImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.UpdateAutoIncColCurrentValueTask;
import com.cubrid.cubridmigration.core.engine.task.imp.UpdateStatisticsTask;
import com.cubrid.cubridmigration.core.engine.task.imp.ViewAlterImportTask;
import com.cubrid.cubridmigration.core.engine.task.imp.ViewSchemaImportTask;

import java.util.List;

/**
 * TaskFactory responses to create migration tasks.
 *
 * @author Kevin Cao
 * @version 1.0 - 2011-8-30 created by Kevin Cao
 */
public class MigrationTaskFactory {

    private MigrationContext context;
    private IMigrationExporter exporter;
    private IMigrationImporter importer;

    public MigrationTaskFactory() {}

    /**
     * initialize ExportTask
     *
     * @param task ExportTask
     * @param isExportRecords boolean
     */
    private void initExportTask(ExportTask task, boolean isExportRecords) {
        if (isExportRecords) {
            task.setImportTaskExecutor(context.getImportRecordExecutor());
        } else {
            task.setImportTaskExecutor(context.getDbObjectExe());
        }

        task.setMigrationEventHandler(context.getEventsHandler());
        task.setMigrationExporter(exporter);
        task.setTaskFactory(this);
    }

    /**
     * createExportFKTask
     *
     * @param fkTable SourceTableConfig
     * @return FKExportTask
     */
    public FKExportTask createExportFKTask(SourceTableConfig fkTable) {
        FKExportTask task = new FKExportTask(context.getConfig(), fkTable);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportFunctionTask
     *
     * @param ft Function
     * @return FunctionExportTask
     */
    public FunctionExportTask createExportFunctionTask(String ft) {
        FunctionExportTask task = new FunctionExportTask(context.getConfig(), ft);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportFunctionHeaderTask
     *
     * @param sfc SourceFunctionConfig
     * @return FunctionHeaderExportTask
     */
    public PlcsqlFunctionHeaderExportTask createExportPlcsqlFunctionHeaderTask(
            SourcePlcsqlFunctionConfig sfc) {
        PlcsqlFunctionHeaderExportTask task =
                new PlcsqlFunctionHeaderExportTask(context.getConfig(), sfc);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportFunctionBodyTask
     *
     * @param sfc SourceFunctionConfig
     * @return FunctionBodyExportTask
     */
    public PlcsqlFunctionBodyExportTask createExportPlcsqlFunctionBodyTask(
            SourcePlcsqlFunctionConfig sfc) {
        PlcsqlFunctionBodyExportTask task =
                new PlcsqlFunctionBodyExportTask(context.getConfig(), sfc);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportIndexTask
     *
     * @param tb SourceTable
     * @return IndexExportTask
     */
    public IndexExportTask createExportIndexTask(SourceTableConfig tb) {
        IndexExportTask task = new IndexExportTask(context.getConfig(), tb);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportPKTask
     *
     * @param tb SourceTable
     * @return PKExportTask
     */
    public PKExportTask createExportPKTask(SourceTableConfig tb) {
        PKExportTask task = new PKExportTask(context.getConfig(), tb);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportProcedureTask
     *
     * @param pd Procedure
     * @return ProcedureExportTask
     */
    public ProcedureExportTask createExportProcedureTask(String pd) {
        ProcedureExportTask task = new ProcedureExportTask(context.getConfig(), pd);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportProcedureTask
     *
     * @param pd SourceProcedureConfig
     * @return ProcedureExportTask
     */
    public PlcsqlProcedureHeaderExportTask createExportPlcsqlProcedureHeaderTask(
            SourcePlcsqlProcedureConfig pd) {
        PlcsqlProcedureHeaderExportTask task =
                new PlcsqlProcedureHeaderExportTask(context.getConfig(), pd);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportProcedureTask
     *
     * @param pd SourceProcedureConfig
     * @return ProcedureExportTask
     */
    public PlcsqlProcedureBodyExportTask createExportPlcsqlProcedureBodyTask(
            SourcePlcsqlProcedureConfig pd) {
        PlcsqlProcedureBodyExportTask task =
                new PlcsqlProcedureBodyExportTask(context.getConfig(), pd);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportTableRecordsTask
     *
     * @param table SourceTable
     * @return TableRecordExportTask
     */
    public TableRecordExportTask createExportTableRecordsTask(SourceTableConfig table) {
        TableRecordExportTask task = new TableRecordExportTask(context, table);
        initExportTask(task, true);
        return task;
    }

    /**
     * createExportTableRecordsRangeTask - one parallel range worker for a table {@code
     * TableSplitPlanner} decided to split. The scheduler must call this once per range and must
     * have already registered the total range count with {@code MigrationStatusManager} before
     * dispatching any of them.
     *
     * @param table SourceTable
     * @param rangeCondition standalone boolean SQL predicate for this range (see {@code
     *     TableSplitPlanner#buildRangeCondition})
     * @return TableRecordRangeExportTask
     */
    public TableRecordRangeExportTask createExportTableRecordsRangeTask(
            SourceTableConfig table, String rangeCondition) {
        TableRecordRangeExportTask task =
                new TableRecordRangeExportTask(context, table, rangeCondition);
        initExportTask(task, true);
        return task;
    }

    /**
     * createExportAllRecordsTask
     *
     * @return XMLRecordExportTask
     */
    public XMLRecordExportTask createExportAllRecordsTask() {
        XMLRecordExportTask task = new XMLRecordExportTask(context);
        initExportTask(task, true);
        return task;
    }

    /**
     * createExportSequenceTask
     *
     * @param sq Sequence
     * @return SequenceExportTask
     */
    public SequenceExportTask createExportSequenceTask(SourceSequenceConfig sq) {
        SequenceExportTask task = new SequenceExportTask(context.getConfig(), sq);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportSynonymTask
     *
     * @param sn Synonym
     * @return SynonymExportTask
     */
    public SynonymExportTask createExportSynonymTask(SourceSynonymConfig sn) {
        SynonymExportTask task = new SynonymExportTask(context.getConfig(), sn);
        initExportTask(task, false);
        return task;
    }

    /**
     * createNoSupportExportSynonymTask
     *
     * @param sn Synonym
     * @return SynonymNoSupportExportTask
     */
    public SynonymNoSupportExportTask createExportNoSupportSynonymTask(SourceSynonymConfig sn) {
        SynonymNoSupportExportTask task = new SynonymNoSupportExportTask(context.getConfig(), sn);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportGrantTask
     *
     * @param gr Grant
     * @return GrantExportTask
     */
    public GrantExportTask createExportGrantTask(SourceGrantConfig gr) {
        GrantExportTask task = new GrantExportTask(context.getConfig(), gr);
        initExportTask(task, false);
        return task;
    }

    /**
     * createNoSupportExportGrantTask
     *
     * @param gr Grant
     * @return GrantNoSupportExportTask
     */
    public GrantNoSupportExportTask createExportNoSupportGrantTask(SourceGrantConfig gr) {
        GrantNoSupportExportTask task = new GrantNoSupportExportTask(context.getConfig(), gr);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportTableSchemaTask
     *
     * @param st SourceTable
     * @return TableSchemaExportTask
     */
    public TableSchemaExportTask createExportTableSchemaTask(SourceTableConfig st) {
        TableSchemaExportTask task = new TableSchemaExportTask(context.getConfig(), st);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportTableSchemaTask
     *
     * @param st SourceTable
     * @return TableSchemaExportTask
     */
    public CSVTableSchemaExportTask createExportCSVTableSchemaTask(SourceCSVConfig st) {
        CSVTableSchemaExportTask task = new CSVTableSchemaExportTask(context.getConfig(), st);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportTriggerTask
     *
     * @param tg Trigger
     * @return TriggerExportTask
     */
    public TriggerExportTask createExportTriggerTask(String tg) {
        TriggerExportTask task = new TriggerExportTask(context.getConfig(), tg);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportViewTask
     *
     * @param vw View
     * @return ViewSchemaExportTask
     */
    public ViewSchemaExportTask createExportViewTask(SourceConfig vw) {
        ViewSchemaExportTask task = new ViewSchemaExportTask(context.getConfig(), vw);
        initExportTask(task, false);
        return task;
    }

    /**
     * createExportViewAlterTask
     *
     * @param vw View
     * @return ViewAlterExportTask
     */
    public ViewAlterExportTask createExportViewAlterTask(SourceConfig vw) {
        ViewAlterExportTask task = new ViewAlterExportTask(context.getConfig(), vw);
        initExportTask(task, false);
        return task;
    }

    /**
     * Initialize the Import task
     *
     * @param task ImportTask
     */
    private void initImportTask(ImportTask task) {
        task.setImporter(importer);
        task.setMigrationEventHandler(context.getEventsHandler());
    }

    /**
     * createImportSchemaTask
     *
     * @param dummySchema
     * @return SchemaImportTask
     */
    public ImportTask createImportSchemaTask(Schema dummySchema) {
        SchemaImportTask task = new SchemaImportTask(dummySchema);
        initImportTask(task);
        return task;
    }

    /**
     * createImportTableSchemaTask
     *
     * @param st TargetTable
     * @param create boolean
     * @param replace boolean
     * @return TableSchemaImportTask
     */
    public ImportTask createImportTableSchemaTask(Table st, boolean create, boolean replace) {
        TableSchemaImportTask task = new TableSchemaImportTask(st);
        initImportTask(task);
        return task;
    }

    /**
     * createImportViewTask
     *
     * @param vw View
     * @return ViewSchemaImportTask
     */
    public ImportTask createImportViewTask(View vw) {
        ViewSchemaImportTask task = new ViewSchemaImportTask(vw);
        initImportTask(task);
        return task;
    }

    /**
     * createImportViewAlterTask
     *
     * @param vw View
     * @return ViewAlterImportTask
     */
    public ImportTask createImportViewAlterTask(View vw) {
        ViewAlterImportTask task = new ViewAlterImportTask(vw);
        initImportTask(task);
        return task;
    }

    /**
     * createImportRecordsTask
     *
     * @param tt SourceTableConfig
     * @param recordsTobeImport recordsTobeImport
     * @return ImportTask
     */
    public ImportTask createImportRecordsTask(
            SourceTableConfig tt, List<Record> recordsTobeImport) {
        return createImportRecordsTask(tt, recordsTobeImport, false);
    }

    /**
     * createImportRecordsTask
     *
     * @param tt SourceTableConfig
     * @param recordsTobeImport recordsTobeImport
     * @param tableKeyed true only for a range of a split table, so the table's ranges share one
     *     import queue; the caller then has to release that queue (see {@code
     *     IRunnableExecutor#releaseKey}) when the table's last range is done
     * @return ImportTask
     */
    public ImportTask createImportRecordsTask(
            SourceTableConfig tt, List<Record> recordsTobeImport, boolean tableKeyed) {
        ImportTask task = new RecordImportTask(tt, recordsTobeImport, tableKeyed);
        initImportTask(task);
        return new ImportDataTaskDecorator(context, task);
    }

    /**
     * createImportPKTask
     *
     * @param pk PK
     * @return PKImportTask
     */
    public ImportTask createImportPKTask(PK pk) {
        PKImportTask task = new PKImportTask(pk);
        initImportTask(task);
        return task;
    }

    /**
     * createImportFKTask
     *
     * @param fk FK
     * @return FKImportTask
     */
    public ImportTask createImportFKTask(FK fk) {
        FKImportTask task = new FKImportTask(fk);
        initImportTask(task);
        return task;
    }

    /**
     * createImportIndexTask
     *
     * @param tb TargetTable
     * @return IndexImportTask
     */
    public ImportTask createImportIndexTask(Table tb) {
        IndexImportTask task =
                new IndexImportTask(tb, context.getConfig().getSelectedTargetIndexes(tb));
        initImportTask(task);
        return task;
    }

    /**
     * createImportSequenceTask
     *
     * @param sq Sequence
     * @return SequenceImportTask
     */
    public ImportTask createImportSequenceTask(Sequence sq) {
        SequenceImportTask task = new SequenceImportTask(sq);
        initImportTask(task);
        return task;
    }

    /**
     * createImportSynonymTask
     *
     * @param sn Synonym
     * @return SynonymImportTask
     */
    public ImportTask createImportSynonymTask(Synonym sn) {
        SynonymImportTask task = new SynonymImportTask(sn);
        initImportTask(task);
        return task;
    }

    /**
     * createImportGrantTask
     *
     * @param gr Grant
     * @return GrantImportTask
     */
    public ImportTask createImportGrantTask(Grant gr) {
        GrantImportTask task = new GrantImportTask(gr);
        initImportTask(task);
        return task;
    }

    /**
     * createImportFunctionTask
     *
     * @param ft Function
     * @return FunctionImportTask
     */
    public ImportTask createImportFunctionTask(Function ft) {
        FunctionImportTask task = new FunctionImportTask(ft);
        initImportTask(task);
        return task;
    }

    /**
     * createImportPlcsqlFunctionHeaderTask
     *
     * @param ft PlcsqlFunction
     * @return PlcsqlFunctionHeaderImportTask
     */
    public ImportTask createImportPlcsqlFunctionHeaderTask(PlcsqlFunction ft) {
        PlcsqlFunctionHeaderImportTask task = new PlcsqlFunctionHeaderImportTask(ft);
        initImportTask(task);
        return task;
    }

    /**
     * createImportPlcsqlFunctionBodyTask
     *
     * @param ft PlcsqlFunction
     * @return PlcsqlFunctionBodyImportTask
     */
    public ImportTask createImportPlcsqlFunctionBodyTask(PlcsqlFunction ft) {
        PlcsqlFunctionBodyImportTask task = new PlcsqlFunctionBodyImportTask(ft);
        initImportTask(task);
        return task;
    }

    /**
     * createImportProcedureTask
     *
     * @param pd Procedure
     * @return ProcedureImportTask
     */
    public ImportTask createImportProcedureTask(Procedure pd) {
        ProcedureImportTask task = new ProcedureImportTask(pd);
        initImportTask(task);
        return task;
    }

    /**
     * createImportPlcsqlProcedureHeaderTask
     *
     * @param pd PlcsqlProcedure
     * @return PlcsqlProcedureHeaderImportTask
     */
    public ImportTask createImportPlcsqlProcedureHeaderTask(PlcsqlProcedure pd) {
        PlcsqlProcedureHeaderImportTask task = new PlcsqlProcedureHeaderImportTask(pd);
        initImportTask(task);
        return task;
    }

    /**
     * createImportPlcsqlProcedureBodyTask
     *
     * @param pd PlcsqlProcedure
     * @return PlcsqlProcedureBodyImportTask
     */
    public ImportTask createImportPlcsqlProcedureBodyTask(PlcsqlProcedure pd) {
        PlcsqlProcedureBodyImportTask task = new PlcsqlProcedureBodyImportTask(pd);
        initImportTask(task);
        return task;
    }

    /**
     * createImportTriggerTask
     *
     * @param tg Trigger
     * @return TriggerImportTask
     */
    public ImportTask createImportTriggerTask(Trigger tg) {
        TriggerImportTask task = new TriggerImportTask(tg);
        initImportTask(task);
        return task;
    }

    /**
     * Create CleanDBTask
     *
     * @return CleanDBTask
     */
    public CleanDBTask createCleanDBTask() {
        final CleanDBTask task = new CleanDBTask(context.getConfig());
        initImportTask(task);
        return task;
    }

    /**
     * Create UpdateStatisticsTask
     *
     * @return UpdateStatisticsTask
     */
    public UpdateStatisticsTask createUpdateStatisticsTask() {
        final UpdateStatisticsTask task = new UpdateStatisticsTask(context.getConfig());
        initImportTask(task);
        return task;
    }

    /**
     * Create SchemaFileListTask
     *
     * @return SchemaFileListTask
     */
    public SchemaFileListTask createSchemaFileListTask() {
        final SchemaFileListTask task = new SchemaFileListTask(context.getConfig());
        initImportTask(task);
        return task;
    }

    /**
     * Create CreateUserSQLTask
     *
     * @return CreateUserSQLTask
     */
    public CreateUserSQLTask createCreateUserSQLTask() {
        final CreateUserSQLTask task = new CreateUserSQLTask(context.getConfig());
        initImportTask(task);
        return task;
    }

    /**
     * Create importing SQL task
     *
     * @param sqlFile String
     * @param sqlList List<String>
     * @param size the bytes of SQL
     * @return ImportTask
     */
    public ImportTask createImportSQLTask(String sqlFile, List<String> sqlList, long size) {
        SQLImportTask task = new SQLImportTask(sqlFile, sqlList, size);
        task.setConfig(context.getConfig());
        task.setMrManager(context);
        initImportTask(task);
        return new ImportDataTaskDecorator(context, task);
    }

    /**
     * createExportSQLTask
     *
     * @param file String
     * @return IMigrationTask
     */
    public SQLExportTask createExportSQLTask(String file) {
        SQLExportTask task = new SQLExportTask(context, file);
        initExportTask(task, true);
        return task;
    }

    /**
     * Create a task that executes SQLs on the target CUBRID database.
     *
     * @param setc SourceEntryTableConfig
     * @param sql to be executed
     * @return ExecuteSQLTask
     */
    public ExecuteSQLTask createExecuteSQLTask(SourceEntryTableConfig setc, String sql) {
        ExecuteSQLTask task = new ExecuteSQLTask(setc, sql);
        initImportTask(task);
        return task;
    }

    /**
     * Create export CSV task
     *
     * @param csv SourceCSVConfig
     * @return IMigrationTask
     */
    public IMigrationTask createExportCSVTask(SourceCSVConfig csv) {
        final CSVExportTask csvExportTask = new CSVExportTask(context, csv);
        initExportTask(csvExportTask, true);
        return csvExportTask;
    }

    /**
     * Create import task
     *
     * @param csvFile SourceCSVConfig
     * @param data List<String[]>
     * @param size long
     * @return CSVImportTask
     */
    public ImportTask createImportTask(SourceCSVConfig csvFile, List<String[]> data, long size) {
        final CSVImportTask task = new CSVImportTask(csvFile, data, size);
        initImportTask(task);
        task.setMrManager(context);
        return new ImportDataTaskDecorator(context, task);
    }

    public void setContext(MigrationContext context) {
        this.context = context;
    }

    public void setExporter(IMigrationExporter exporter) {
        this.exporter = exporter;
    }

    public void setImporter(IMigrationImporter importer) {
        this.importer = importer;
    }

    /**
     * createUpdateAiColumnsCurValTask
     *
     * @param config MigrationConfiguration
     * @return IMigrationTask
     */
    public IMigrationTask createUpdateAiColumnsCurValTask(MigrationConfiguration config) {
        UpdateAutoIncColCurrentValueTask result = new UpdateAutoIncColCurrentValueTask(config);
        initImportTask(result);
        return result;
    }

    public AllPlcsqlProcedureHeaderDDLTask createAllPlcsqlProcedureHeaderDDL() {
        AllPlcsqlProcedureHeaderDDLTask task =
                new AllPlcsqlProcedureHeaderDDLTask(context.getConfig());
        initImportTask(task);
        return task;
    }

    public AllPlcsqlProcedureDDLTask createAllPlcsqlProcedureDDL() {
        AllPlcsqlProcedureDDLTask task = new AllPlcsqlProcedureDDLTask(context.getConfig());
        initImportTask(task);
        return task;
    }

    public PlcsqlProcedureSourceAndDropDDLTask createPlcsqlProcedureSourceAndDropDDL() {
        PlcsqlProcedureSourceAndDropDDLTask task =
                new PlcsqlProcedureSourceAndDropDDLTask(context.getConfig());
        initImportTask(task);
        return task;
    }

    public AllPlcsqlFunctionHeaderDDLTask createAllPlcsqlFunctionHeaderDDL() {
        AllPlcsqlFunctionHeaderDDLTask task =
                new AllPlcsqlFunctionHeaderDDLTask(context.getConfig());
        initImportTask(task);
        return task;
    }

    public AllPlcsqlFunctionDDLTask createAllPlcsqlFunctionDDL() {
        AllPlcsqlFunctionDDLTask task = new AllPlcsqlFunctionDDLTask(context.getConfig());
        initImportTask(task);
        return task;
    }

    public PlcsqlFunctionSourceAndDropDDLTask createPlcsqlFunctionSourceAndDropDDL() {
        PlcsqlFunctionSourceAndDropDDLTask task =
                new PlcsqlFunctionSourceAndDropDDLTask(context.getConfig());
        initImportTask(task);
        return task;
    }
}
