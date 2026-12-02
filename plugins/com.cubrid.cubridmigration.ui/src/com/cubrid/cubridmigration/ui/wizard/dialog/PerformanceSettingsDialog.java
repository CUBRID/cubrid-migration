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
package com.cubrid.cubridmigration.ui.wizard.dialog;

import com.cubrid.cubridmigration.core.dbtype.DatabaseType;
import com.cubrid.cubridmigration.core.engine.config.MigrationConfiguration;
import com.cubrid.cubridmigration.ui.common.UICommonTool;
import com.cubrid.cubridmigration.ui.message.Messages;
import com.cubrid.cubridmigration.ui.preference.MigrationConfigPage;

import org.eclipse.jface.dialogs.Dialog;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.events.SelectionListener;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Spinner;

import java.math.BigInteger;
import java.text.MessageFormat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;

/**
 * Performance settings dialog
 *
 * @author cn13425
 * @version 1.0 - 2013-01-22 created by cn13425
 */
public class PerformanceSettingsDialog extends Dialog {

    private static final int DEFAULT_ID = -1001;

    private final MigrationConfiguration config;

    private Spinner txtThreadCount;

    private Spinner txtMaxImportThreadCountPerTable;

    private Spinner txtPageCount;

    private Spinner txtCommitCount;

    private Spinner txtFileMaxSize;

    private Button btnImplicitEstimate;

    private Button btnParallelExportEnabled;

    private Spinner txtParallelExportDefaultDegree;

    private Spinner txtParallelExportMinRowCount;

    /** Whether a number outside the degree Spinner's range was typed into it. */
    private TypedRangeGuard degreeGuard;

    /** Whether a number outside the min-row-count Spinner's range was typed into it. */
    private TypedRangeGuard minRowCountGuard;

    /** What the min-row-count Spinner showed when the dialog opened. */
    private int initialMinRowCountSelection;

    /** The parallel export choice to bring back when implicit estimate is cleared again. */
    private boolean parallelExportSelectedBeforeImplicit;

    private Button btnRecordSerializationEnabled;

    public PerformanceSettingsDialog(Shell parentShell, MigrationConfiguration config) {
        super(parentShell);
        this.config = config;
    }

    public boolean isHelpAvailable() {
        return false;
    }

    /**
     * createDialogArea
     *
     * @param parent Composite
     * @return Control
     */
    protected Control createDialogArea(Composite parent) {
        final Composite composite = new Composite(parent, SWT.NONE);
        composite.setLayout(new GridLayout());
        composite.setLayoutData(new GridData(GridData.FILL_BOTH));

        final Composite container = new Composite(composite, SWT.BORDER);
        container.setLayout(new GridLayout(2, false));
        container.setLayoutData(new GridData(GridData.FILL_BOTH));

        Label lblThreadCount = new Label(container, SWT.NONE);
        lblThreadCount.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));
        lblThreadCount.setText(Messages.btnThreadCount);

        txtThreadCount = new Spinner(container, SWT.BORDER);
        txtThreadCount.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        txtThreadCount.setValues(config.getExportThreadCount(), 1, 50, 0, 1, 5);

        Label lblImportThreadCount = new Label(container, SWT.NONE);
        lblImportThreadCount.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));
        lblImportThreadCount.setText(Messages.maxImportThreadCountPerTable);

        txtMaxImportThreadCountPerTable = new Spinner(container, SWT.BORDER);
        txtMaxImportThreadCountPerTable.setLayoutData(
                new GridData(SWT.FILL, SWT.CENTER, true, false));
        txtMaxImportThreadCountPerTable.setValues(config.getImportThreadCount(), 1, 50, 0, 1, 5);

        if (isSupportPageQuery()) {
            Label lblPageCount = new Label(container, SWT.NONE);
            lblPageCount.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));
            lblPageCount.setText(Messages.btnPageFetchingCount);

            txtPageCount = new Spinner(container, SWT.BORDER);
            txtPageCount.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
            txtPageCount.setValues(
                    config.getPageFetchCount(), 100, Integer.MAX_VALUE, 0, 100, 1000);
        }

        Label lblCommitCount = new Label(container, SWT.NONE);
        lblCommitCount.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));
        lblCommitCount.setText(Messages.btnCommitCount);

        txtCommitCount = new Spinner(container, SWT.BORDER);
        txtCommitCount.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        txtCommitCount.setValues(
                config.getCommitCount(),
                MigrationConfigPage.MIN_CC,
                MigrationConfigPage.MAX_CC,
                0,
                1,
                1000);

        if (config.targetIsFile() && config.isOneTableOneFile()) {
            Label lblMaxSize = new Label(container, SWT.NONE);
            lblMaxSize.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));
            lblMaxSize.setText(Messages.lblFileMaxSize);

            txtFileMaxSize = new Spinner(container, SWT.BORDER);
            txtFileMaxSize.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
            txtFileMaxSize.setToolTipText(Messages.ttFileMaxSize);
            int maxValue = Integer.MAX_VALUE;
            if (config.getDestType() == MigrationConfiguration.DEST_XLS) {
                maxValue = MigrationConfiguration.XLS_MAX_COUNT;
            } else if (config.getDestType() == MigrationConfiguration.DEST_XLSX) {
                maxValue = MigrationConfiguration.XLSX_MAX_COUNT;
            }
            txtFileMaxSize.setValues(config.getMaxCountPerFile(), 0, maxValue, 0, 1, 1000);
        }
        Label lblImplicit = new Label(container, SWT.NONE);
        lblImplicit.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));
        // lblImplicit.setText(Messages.lblImplicitEstimate);

        btnImplicitEstimate = new Button(container, SWT.CHECK);
        btnImplicitEstimate.setSelection(config.isImplicitEstimate());
        btnImplicitEstimate.setText(Messages.lblImplicitEstimate);
        // btnImplicitEstimate.setText(Messages.btnImplicitEstimate);
        btnImplicitEstimate.addSelectionListener(
                new SelectionListener() {
                    public void widgetSelected(SelectionEvent ex) {
                        if (btnImplicitEstimate.getSelection()) {
                            UICommonTool.openInformationBox(
                                    getShell(), Messages.msgWarning, Messages.msgImplicitEstimate);
                            if (btnParallelExportEnabled != null
                                    && btnParallelExportEnabled.getSelection()) {
                                warnImplicitEstimateDisablesSplit();
                            }
                        }
                        applyImplicitEstimateToParallelExport();
                    }

                    public void widgetDefaultSelected(SelectionEvent ex) {}
                });

        //		if (config.getSourceDBType() == DatabaseType.CUBRID) {
        //			btnImplicitEstimate.setSelection(false);
        //			btnImplicitEstimate.setEnabled(false);
        //		}

        if (supportsParallelExport()) {
            Label lblParallelExport = new Label(container, SWT.NONE);
            lblParallelExport.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));

            btnParallelExportEnabled = new Button(container, SWT.CHECK);
            btnParallelExportEnabled.setSelection(config.isParallelExportEnabled());
            btnParallelExportEnabled.setText(Messages.lblParallelExportEnabled);

            Label lblParallelExportDegree = new Label(container, SWT.NONE);
            lblParallelExportDegree.setLayoutData(
                    new GridData(SWT.RIGHT, SWT.CENTER, false, false));
            lblParallelExportDegree.setText(Messages.lblParallelExportDefaultDegree);
            String degreeTip = degreeRangeText(Messages.ttParallelExportDefaultDegree);
            lblParallelExportDegree.setToolTipText(degreeTip);

            txtParallelExportDefaultDegree = new Spinner(container, SWT.BORDER);
            txtParallelExportDefaultDegree.setToolTipText(degreeTip);
            txtParallelExportDefaultDegree.setLayoutData(
                    new GridData(SWT.FILL, SWT.CENTER, true, false));
            txtParallelExportDefaultDegree.setValues(
                    config.getParallelExportDefaultDegree(),
                    MigrationConfiguration.MIN_PARALLEL_EXPORT_DEGREE,
                    MigrationConfiguration.MAX_PARALLEL_EXPORT_DEGREE,
                    0,
                    1,
                    4);
            degreeGuard =
                    new TypedRangeGuard(
                            txtParallelExportDefaultDegree,
                            MigrationConfiguration.MIN_PARALLEL_EXPORT_DEGREE,
                            MigrationConfiguration.MAX_PARALLEL_EXPORT_DEGREE);
            txtParallelExportDefaultDegree.addListener(SWT.Verify, degreeGuard);
            txtParallelExportDefaultDegree.addListener(
                    SWT.FocusOut, event -> scheduleRangeNotice());

            Label lblParallelExportMinRowCount = new Label(container, SWT.NONE);
            lblParallelExportMinRowCount.setLayoutData(
                    new GridData(SWT.RIGHT, SWT.CENTER, false, false));
            lblParallelExportMinRowCount.setText(Messages.lblParallelExportMinRowCount);
            lblParallelExportMinRowCount.setToolTipText(minRowCountTip());

            // The Spinner is int-based, so the threshold is limited to the int range here.
            txtParallelExportMinRowCount = new Spinner(container, SWT.BORDER);
            txtParallelExportMinRowCount.setToolTipText(minRowCountTip());
            txtParallelExportMinRowCount.setLayoutData(
                    new GridData(SWT.FILL, SWT.CENTER, true, false));
            // The saved threshold is a long, the Spinner only holds an int: show the nearest
            // value it can, and remember what was shown so okPressed() can tell whether the user
            // really edited the field (see there).
            txtParallelExportMinRowCount.setValues(
                    toSpinnerRange(config.getParallelExportMinRowCount()),
                    0,
                    Integer.MAX_VALUE,
                    0,
                    100_000,
                    1_000_000);
            minRowCountGuard =
                    new TypedRangeGuard(txtParallelExportMinRowCount, 0, Integer.MAX_VALUE);
            txtParallelExportMinRowCount.addListener(SWT.Verify, minRowCountGuard);
            txtParallelExportMinRowCount.addListener(SWT.FocusOut, event -> scheduleRangeNotice());
            initialMinRowCountSelection = txtParallelExportMinRowCount.getSelection();
            if (config.getParallelExportMinRowCount() > Integer.MAX_VALUE) {
                warnMinRowCountOverLimit(config.getParallelExportMinRowCount());
            }

            applyImplicitEstimateToParallelExport();

            btnParallelExportEnabled.addSelectionListener(
                    new SelectionListener() {
                        public void widgetSelected(SelectionEvent ex) {
                            updateParallelExportFields();
                            if (btnParallelExportEnabled.getSelection()) {
                                UICommonTool.openInformationBox(
                                        getShell(), Messages.msgWarning, parallelExportNotice());
                            }
                        }

                        public void widgetDefaultSelected(SelectionEvent ex) {}
                    });
        }

        if (supportsRecordSerialization()) {
            Label lblRecordSerialization = new Label(container, SWT.NONE);
            lblRecordSerialization.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, false, false));

            btnRecordSerializationEnabled = new Button(container, SWT.CHECK);
            btnRecordSerializationEnabled.setSelection(config.isRecordSerializationEnabled());
            btnRecordSerializationEnabled.setText(Messages.lblRecordSerializationEnabled);
            btnRecordSerializationEnabled.addSelectionListener(
                    new SelectionListener() {
                        public void widgetSelected(SelectionEvent ex) {
                            if (btnRecordSerializationEnabled.getSelection()) {
                                UICommonTool.openInformationBox(
                                        getShell(),
                                        Messages.msgWarning,
                                        Messages.msgRecordSerialization);
                            }
                        }

                        public void widgetDefaultSelected(SelectionEvent ex) {}
                    });
        }

        return parent;
    }

    /** Clamps a long threshold into what an int Spinner can hold (0 to Integer.MAX_VALUE). */
    private static int toSpinnerRange(long value) {
        return (int) Math.max(0L, Math.min(value, Integer.MAX_VALUE));
    }

    /**
     * Turns the parallel export option off and greys it out while implicit estimate is checked:
     * splitting decides on counted row counts, which implicit estimate skips, so the migration does
     * not split then either (see {@code MigrationTasksScheduler#scheduleTableExport}). The box is
     * unchecked, not just disabled, so it never looks selected while it cannot apply. Clearing
     * implicit estimate in the same dialog brings the earlier choice back.
     */
    private void applyImplicitEstimateToParallelExport() {
        if (btnParallelExportEnabled == null) {
            return;
        }
        if (btnImplicitEstimate.getSelection()) {
            if (btnParallelExportEnabled.getEnabled()) {
                parallelExportSelectedBeforeImplicit = btnParallelExportEnabled.getSelection();
            }
            btnParallelExportEnabled.setSelection(false);
            btnParallelExportEnabled.setEnabled(false);
        } else if (!btnParallelExportEnabled.getEnabled()) {
            btnParallelExportEnabled.setEnabled(true);
            btnParallelExportEnabled.setSelection(parallelExportSelectedBeforeImplicit);
        }
        updateParallelExportFields();
    }

    /** The degree and minimum row count fields only apply while parallel export is selected. */
    private void updateParallelExportFields() {
        boolean on =
                btnParallelExportEnabled.getEnabled() && btnParallelExportEnabled.getSelection();
        txtParallelExportDefaultDegree.setEnabled(on);
        txtParallelExportMinRowCount.setEnabled(on);
    }

    /**
     * The notice shown when parallel export is turned on. With an online target it also says that
     * the gain may be small: splitting only reads a table in parallel, while its rows are still
     * written to the target database by that table's import threads, usually the slower side.
     */
    private String parallelExportNotice() {
        if (!config.targetIsOnline()) {
            return Messages.msgParallelExport;
        }
        return Messages.msgParallelExport + "\n\n" + Messages.msgParallelExportOnlineTarget;
    }

    /**
     * Tells the user that checking implicit estimate turns the selected parallel export off, since
     * splitting needs the counted row counts that implicit estimate skips.
     */
    private void warnImplicitEstimateDisablesSplit() {
        UICommonTool.openInformationBox(
                getShell(), Messages.msgWarning, Messages.msgImplicitEstimateDisablesSplit);
    }

    /**
     * Tells the user that the saved threshold is beyond what this screen can show and stays as it
     * is unless the field is changed. Shown once the dialog is open, not while it is being built.
     */
    private void warnMinRowCountOverLimit(final long savedValue) {
        final Shell shell = getShell();
        shell.getDisplay()
                .asyncExec(
                        new Runnable() {
                            public void run() {
                                if (shell.isDisposed()) {
                                    return;
                                }
                                NumberFormat format = NumberFormat.getIntegerInstance();
                                UICommonTool.openMsgBox(
                                        shell,
                                        MessageDialog.WARNING,
                                        Messages.msgWarning,
                                        MessageFormat.format(
                                                Messages.msgParallelExportMinRowCountOverLimit,
                                                format.format(savedValue),
                                                format.format(Integer.MAX_VALUE)),
                                        new String[] {Messages.btnOK});
                            }
                        });
    }

    /**
     * Parallel range export is only wired up for online JDBC sources. CUBRID sources are supported
     * too: {@code CUBRIDJDBCExporter} overrides the range-based export path (not just the
     * single-task path) so its special-column PK optimization and incremental "resume from target
     * max" logic still apply per range; the latter is additionally excluded per-table by {@code
     * MigrationTasksScheduler#scheduleTableExport} since it cannot be range-split.
     *
     * @return true if this migration's source can use parallel export
     */
    private boolean supportsParallelExport() {
        return config.sourceIsOnline();
    }

    /**
     * Serializing records to dump-file strings during export only makes sense - and is only safe -
     * for the CUBRID unload/dump target: {@code JDBCExporter} reuses the same {@code
     * Data2StrTranslator} the dump-file importer already builds, and binding a value to an online
     * target still needs the original typed value, not a pre-joined string.
     *
     * @return true if this migration's target can use export-side record serialization
     */
    private boolean supportsRecordSerialization() {
        return config.targetIsDBDump();
    }

    private boolean isSupportPageQuery() {
        return config.sourceIsOnline()
                && (config.getSourceDBType().getID() == DatabaseType.CUBRID.getID()
                        || config.getSourceDBType().getID() == DatabaseType.MSSQL.getID());
    }

    /** constrainShellSize */
    protected void constrainShellSize() {
        super.constrainShellSize();
        getShell().setMinimumSize(550, 220);
        getShell().setText(Messages.titlePerformanceSettings);
    }

    /**
     * createButtonsForButtonBar
     *
     * @param parent Composite
     */
    protected void createButtonsForButtonBar(Composite parent) {
        createButton(parent, DEFAULT_ID, Messages.btnDefaultURL, false);
        Button btnOK = createButton(parent, IDialogConstants.OK_ID, Messages.btnOK, true);
        createButton(parent, IDialogConstants.CANCEL_ID, Messages.btnCancel, false);
        btnOK.setEnabled(true);
    }

    /**
     * @return shell style
     */
    protected int getShellStyle() {
        return super.getShellStyle() | SWT.RESIZE | SWT.MAX;
    }

    /**
     * buttonPressed
     *
     * @param buttonId int
     */
    protected void buttonPressed(int buttonId) {
        if (buttonId == DEFAULT_ID) {
            txtThreadCount.setValues(
                    MigrationConfigPage.getDefaultExportThreadCount(), 1, 50, 0, 1, 1);
            txtMaxImportThreadCountPerTable.setValues(
                    MigrationConfigPage.getDefaultImpportThreadCountEachTable(), 1, 50, 0, 1, 1);
            if (txtPageCount != null) {
                txtPageCount.setValues(
                        MigrationConfigPage.getPageFetchingCount(),
                        1,
                        Integer.MAX_VALUE,
                        0,
                        100,
                        1000);
            }
            if (txtFileMaxSize != null) {
                config.setMaxCountPerFile(0);
            }
            txtCommitCount.setValues(
                    MigrationConfigPage.getCommitCount(),
                    MigrationConfigPage.MIN_CC,
                    MigrationConfigPage.MAX_CC,
                    0,
                    100,
                    1000);
            btnImplicitEstimate.setSelection(false);
            if (btnParallelExportEnabled != null) {
                btnParallelExportEnabled.setSelection(false);
                txtParallelExportDefaultDegree.setValues(
                        MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_DEGREE,
                        MigrationConfiguration.MIN_PARALLEL_EXPORT_DEGREE,
                        MigrationConfiguration.MAX_PARALLEL_EXPORT_DEGREE,
                        0,
                        1,
                        4);
                txtParallelExportDefaultDegree.setEnabled(false);
                txtParallelExportMinRowCount.setValues(
                        1_000_000, 0, Integer.MAX_VALUE, 0, 100_000, 1_000_000);
                txtParallelExportMinRowCount.setEnabled(false);
                btnParallelExportEnabled.setEnabled(true);
                parallelExportSelectedBeforeImplicit = false;
                updateParallelExportFields();
            }
            if (btnRecordSerializationEnabled != null) {
                btnRecordSerializationEnabled.setSelection(false);
            }
        }
        super.buttonPressed(buttonId);
    }

    /**
     * Whether the degree typed into the spinner is within the allowed range. The spinner itself
     * keeps a typed number above its maximum in the text and silently reports its last valid value
     * instead, so the text is checked here to refuse it rather than save something else.
     */
    private boolean isParallelExportDegreeTextValid() {
        if (txtParallelExportDefaultDegree == null || !txtParallelExportDefaultDegree.isEnabled()) {
            return true;
        }
        try {
            int degree = Integer.parseInt(txtParallelExportDefaultDegree.getText().trim());
            return degree >= MigrationConfiguration.MIN_PARALLEL_EXPORT_DEGREE
                    && degree <= MigrationConfiguration.MAX_PARALLEL_EXPORT_DEGREE;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    /**
     * Fills the allowed degree range and the default into a message with {0}, {1} and {2}
     * placeholders.
     */
    private static String degreeRangeText(String pattern) {
        return MessageFormat.format(
                pattern,
                MigrationConfiguration.MIN_PARALLEL_EXPORT_DEGREE,
                MigrationConfiguration.MAX_PARALLEL_EXPORT_DEGREE,
                MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_DEGREE);
    }

    /** Fills the largest minimum row count and the default into the min row count tooltip. */
    private static String minRowCountTip() {
        NumberFormat format = NumberFormat.getIntegerInstance();
        return MessageFormat.format(
                Messages.ttParallelExportMinRowCount,
                format.format(MigrationConfiguration.MAX_PARALLEL_EXPORT_MIN_ROW_COUNT),
                format.format(MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_MIN_ROW_COUNT));
    }

    /**
     * Tells the user about a degree or minimum row count that is out of range, puts the default
     * back and leaves the dialog open. Called when OK is pressed and when focus leaves a Spinner;
     * whichever comes first reports it, the other finds nothing left to report.
     *
     * @return whether a notice was shown
     */
    private boolean noticeOutOfRangeValues() {
        // The typed number is checked as well as the text: the text no longer shows it once the
        // Spinner has lost focus and cut it down to a number in range.
        boolean degreeInvalid =
                (degreeGuard != null
                                && degreeGuard.consumeOutOfRange()
                                && txtParallelExportDefaultDegree.isEnabled())
                        || !isParallelExportDegreeTextValid();
        boolean minRowCountInvalid =
                minRowCountGuard != null
                        && minRowCountGuard.consumeOutOfRange()
                        && txtParallelExportMinRowCount.isEnabled();
        if (degreeInvalid || minRowCountInvalid) {
            // Each field that was out of range goes back to its default, and the dialog stays
            // open so the user sees what is going to be saved.
            List<String> notices = new ArrayList<String>();
            if (degreeInvalid) {
                txtParallelExportDefaultDegree.setSelection(
                        MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_DEGREE);
                notices.add(
                        MessageFormat.format(
                                Messages.msgParallelExportDegreeOutOfRange,
                                MigrationConfiguration.MIN_PARALLEL_EXPORT_DEGREE,
                                MigrationConfiguration.MAX_PARALLEL_EXPORT_DEGREE,
                                MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_DEGREE));
            }
            if (minRowCountInvalid) {
                txtParallelExportMinRowCount.setSelection(
                        (int) MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_MIN_ROW_COUNT);
                NumberFormat format = NumberFormat.getIntegerInstance();
                notices.add(
                        MessageFormat.format(
                                Messages.msgParallelExportMinRowCountOutOfRange,
                                format.format(
                                        MigrationConfiguration.MAX_PARALLEL_EXPORT_MIN_ROW_COUNT),
                                format.format(
                                        MigrationConfiguration
                                                .DEFAULT_PARALLEL_EXPORT_MIN_ROW_COUNT)));
            }
            UICommonTool.openMsgBox(
                    getShell(),
                    MessageDialog.WARNING,
                    Messages.msgWarning,
                    String.join("\n\n", notices),
                    new String[] {Messages.btnOK});
            (degreeInvalid ? txtParallelExportDefaultDegree : txtParallelExportMinRowCount)
                    .setFocus();
            return true;
        }
        return false;
    }

    /**
     * Reports an out-of-range number once the Spinner has lost focus. It runs after the focus event
     * has been handled, not inside it, because the notice changes the focus itself. A click on OK
     * that is still going on then lands on the notice, so OK is pressed again.
     */
    private void scheduleRangeNotice() {
        Shell shell = getShell();
        if (shell == null || shell.isDisposed()) {
            return;
        }
        shell.getDisplay()
                .asyncExec(
                        () -> {
                            Shell current = getShell();
                            if (current != null && !current.isDisposed()) {
                                noticeOutOfRangeValues();
                            }
                        });
    }

    /** If OK button pressed */
    protected void okPressed() {
        if (noticeOutOfRangeValues()) {
            return;
        }
        config.setExportThreadCount(txtThreadCount.getSelection());
        config.setImportThreadCount(txtMaxImportThreadCountPerTable.getSelection());
        config.setCommitCount(txtCommitCount.getSelection());
        if (txtPageCount != null) {
            config.setPageFetchCount(txtPageCount.getSelection());
        }
        if (txtFileMaxSize != null) {
            config.setMaxCountPerFile(txtFileMaxSize.getSelection());
        }
        config.setImplicitEstimate(btnImplicitEstimate.getSelection());
        if (btnParallelExportEnabled != null) {
            config.setParallelExportEnabled(btnParallelExportEnabled.getSelection());
            config.setParallelExportDefaultDegree(txtParallelExportDefaultDegree.getSelection());
            // A saved value above the int range was shown clamped. Writing that back unchanged
            // would silently lower the user's threshold, so only an edited field replaces it.
            if (txtParallelExportMinRowCount.getSelection() != initialMinRowCountSelection) {
                config.setParallelExportMinRowCount(txtParallelExportMinRowCount.getSelection());
            }
        }
        if (btnRecordSerializationEnabled != null) {
            config.setRecordSerializationEnabled(btnRecordSerializationEnabled.getSelection());
        }
        super.okPressed();
    }

    /**
     * Remembers that a number outside a Spinner's range was typed into it. The Spinner keeps such a
     * number in its text only while it has focus: once focus leaves (a click on OK does that first)
     * it cuts the number down to the longest leading part still in range (500 becomes 50 in 2..64),
     * or back to its earlier value when no leading part is, so OK can no longer see what was typed.
     */
    private static final class TypedRangeGuard implements Listener {
        private final Spinner spinner;
        private final BigInteger min;
        private final BigInteger max;
        private boolean outOfRange;

        TypedRangeGuard(Spinner spinner, long min, long max) {
            this.spinner = spinner;
            this.min = BigInteger.valueOf(min);
            this.max = BigInteger.valueOf(max);
        }

        /** Called before the Spinner's text changes, with the text about to replace a range. */
        @Override
        public void handleEvent(Event event) {
            // The Spinner cutting the number down fires this too, after focus has left.
            if (!spinner.isFocusControl()) {
                return;
            }
            String current = spinner.getText();
            String typed =
                    current.substring(0, event.start) + event.text + current.substring(event.end);
            outOfRange = !typed.matches("\\d+") || isOutside(new BigInteger(typed));
        }

        private boolean isOutside(BigInteger value) {
            return value.compareTo(min) < 0 || value.compareTo(max) > 0;
        }

        /**
         * @return whether the last thing typed was out of range (or empty); forgets it, so the
         *     value the Spinner shows afterwards is accepted as it is
         */
        boolean consumeOutOfRange() {
            boolean result = outOfRange;
            outOfRange = false;
            return result;
        }
    }
}
