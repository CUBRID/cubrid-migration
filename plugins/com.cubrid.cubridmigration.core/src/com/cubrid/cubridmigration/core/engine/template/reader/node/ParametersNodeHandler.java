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
package com.cubrid.cubridmigration.core.engine.template.reader.node;

import static com.cubrid.cubridmigration.core.engine.template.MigrationTemplateUtils.getBoolean;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_COMMIT_COUNT;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_EXPORT_THREAD;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_IMPLICIT_ESTIMATE_PROGRESS;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_IMPORT_THREAD;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_PAGE_FETCH_COUNT;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_PARALLEL_EXPORT_DEFAULT_DEGREE;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_PARALLEL_EXPORT_ENABLED;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_PARALLEL_EXPORT_MIN_ROW_COUNT;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_RECORD_SERIALIZATION_ENABLED;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_UPDATE_STATISTICS;

import com.cubrid.common.log.LogUtil;
import com.cubrid.cubridmigration.core.engine.config.MigrationConfiguration;
import com.cubrid.cubridmigration.mysql.trans.MySQL2CUBRIDMigParas;

import org.slf4j.Logger;
import org.xml.sax.Attributes;

import java.math.BigInteger;

/** A SAX handler for parsing the <params> configuration section of a migration template. */
public class ParametersNodeHandler {

    private static final Logger LOG = LogUtil.getLogger(ParametersNodeHandler.class);

    public void parse(MigrationConfiguration config, Attributes attributes) {
        config.setExportThreadCount(Integer.parseInt(attributes.getValue(ATTR_EXPORT_THREAD)));
        String attrImportThread = attributes.getValue(ATTR_IMPORT_THREAD);
        attrImportThread =
                attrImportThread == null ? ("" + config.getExportThreadCount()) : attrImportThread;
        config.setImportThreadCount(Integer.parseInt(attrImportThread));
        config.setCommitCount(Integer.parseInt(attributes.getValue(ATTR_COMMIT_COUNT)));
        final String fetchCount = attributes.getValue(ATTR_PAGE_FETCH_COUNT);
        config.setPageFetchCount(fetchCount == null ? 1000 : Integer.parseInt(fetchCount));
        config.setImplicitEstimate(
                getBoolean(attributes.getValue(ATTR_IMPLICIT_ESTIMATE_PROGRESS), false));
        config.setUpdateStatistics(getBoolean(attributes.getValue(ATTR_UPDATE_STATISTICS), true));

        // Optional/new: absent on templates saved before parallel export existed, so keep the
        // defaults (disabled) instead of failing to parse a null value.
        config.setParallelExportEnabled(
                getBoolean(attributes.getValue(ATTR_PARALLEL_EXPORT_ENABLED), false));
        final String parallelDegree = attributes.getValue(ATTR_PARALLEL_EXPORT_DEFAULT_DEGREE);
        if (parallelDegree != null) {
            config.setParallelExportDefaultDegree(readParallelExportDegree(parallelDegree));
        }
        final String parallelMinRowCount = attributes.getValue(ATTR_PARALLEL_EXPORT_MIN_ROW_COUNT);
        if (parallelMinRowCount != null) {
            config.setParallelExportMinRowCount(readParallelExportMinRowCount(parallelMinRowCount));
        }
        // Optional/new: absent on templates saved before record serialization existed.
        config.setRecordSerializationEnabled(
                getBoolean(attributes.getValue(ATTR_RECORD_SERIALIZATION_ENABLED), false));

        setOtherParamIfPresent(config, attributes, MySQL2CUBRIDMigParas.UNPARSED_TIME);
        setOtherParamIfPresent(config, attributes, MySQL2CUBRIDMigParas.UNPARSED_DATE);
        setOtherParamIfPresent(config, attributes, MySQL2CUBRIDMigParas.UNPARSED_TIMESTAMP);
        setOtherParamIfPresent(config, attributes, MySQL2CUBRIDMigParas.REPLAXE_CHAR0);
    }

    /**
     * Reads the parallel export degree of a script, which can be edited by hand: a whole number
     * outside {@link MigrationConfiguration#MIN_PARALLEL_EXPORT_DEGREE}..{@link
     * MigrationConfiguration#MAX_PARALLEL_EXPORT_DEGREE} is moved to the nearest end of the range,
     * and anything that is not a whole number falls back to {@link
     * MigrationConfiguration#DEFAULT_PARALLEL_EXPORT_DEGREE}. Both are logged, since the settings
     * dialog would have saved neither.
     *
     * @param value the attribute value as written in the script
     * @return the degree to use
     */
    private static int readParallelExportDegree(String value) {
        final String text = value.trim();
        if (!text.matches("[+-]?\\d+")) {
            LOG.warn(
                    ATTR_PARALLEL_EXPORT_DEFAULT_DEGREE
                            + "=\""
                            + value
                            + "\" is not a whole number; using the default "
                            + MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_DEGREE
                            + ".");
            return MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_DEGREE;
        }
        // Compared as a BigInteger, so a number too long for an int is still above the range
        // rather than "not a number".
        final BigInteger number = new BigInteger(text);
        final BigInteger min =
                BigInteger.valueOf(MigrationConfiguration.MIN_PARALLEL_EXPORT_DEGREE);
        final BigInteger max =
                BigInteger.valueOf(MigrationConfiguration.MAX_PARALLEL_EXPORT_DEGREE);
        final BigInteger allowed = number.max(min).min(max);
        if (allowed.compareTo(number) != 0) {
            LOG.warn(
                    ATTR_PARALLEL_EXPORT_DEFAULT_DEGREE
                            + "="
                            + text
                            + " is outside "
                            + min
                            + ".."
                            + max
                            + "; using "
                            + allowed
                            + ".");
        }
        return allowed.intValue();
    }

    /**
     * Reads the minimum row count of a script, which can be edited by hand. The settings dialog
     * only holds 0..{@link MigrationConfiguration#MAX_PARALLEL_EXPORT_MIN_ROW_COUNT}, so a negative
     * value is read as 0 (no minimum), a larger one as the maximum (no table reaches it, so nothing
     * is split), and anything that is not a whole number falls back to {@link
     * MigrationConfiguration#DEFAULT_PARALLEL_EXPORT_MIN_ROW_COUNT}. Each of these is logged, since
     * the settings dialog would have saved none of them.
     *
     * @param value the attribute value as written in the script
     * @return the minimum row count to use
     */
    private static long readParallelExportMinRowCount(String value) {
        final String text = value.trim();
        if (!text.matches("[+-]?\\d+")) {
            LOG.warn(
                    ATTR_PARALLEL_EXPORT_MIN_ROW_COUNT
                            + "=\""
                            + value
                            + "\" is not a whole number; using the default "
                            + MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_MIN_ROW_COUNT
                            + ".");
            return MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_MIN_ROW_COUNT;
        }
        // Compared as a BigInteger, so a number too long for a long is still above the range
        // rather than "not a number".
        final BigInteger number = new BigInteger(text);
        final BigInteger max =
                BigInteger.valueOf(MigrationConfiguration.MAX_PARALLEL_EXPORT_MIN_ROW_COUNT);
        final BigInteger allowed = number.max(BigInteger.ZERO).min(max);
        if (allowed.compareTo(number) != 0) {
            LOG.warn(
                    ATTR_PARALLEL_EXPORT_MIN_ROW_COUNT
                            + "="
                            + text
                            + " is outside 0.."
                            + max
                            + "; using "
                            + allowed
                            + ".");
        }
        return allowed.longValue();
    }

    private void setOtherParamIfPresent(
            MigrationConfiguration config, Attributes attributes, String paramName) {
        String value = attributes.getValue(paramName);
        if (value != null) {
            config.putOtherParam(paramName, value);
        }
    }
}
