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

import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_COMMIT_COUNT;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_EXPORT_THREAD;
import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.ATTR_PARALLEL_EXPORT_DEFAULT_DEGREE;

import static org.assertj.core.api.Assertions.assertThat;

import com.cubrid.cubridmigration.core.engine.config.MigrationConfiguration;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.xml.sax.helpers.AttributesImpl;

/** Covers how {@link ParametersNodeHandler} reads the parallel export degree of a script. */
@DisplayName("ParametersNodeHandler")
class ParametersNodeHandlerTest {

    private static final ParametersNodeHandler HANDLER = new ParametersNodeHandler();

    @ParameterizedTest(name = "[{index}] parallel_export_default_degree=\"{0}\" -> {1}")
    @DisplayName("a script degree outside 2..64 is read as the nearest end of the range")
    @CsvSource({
        // Inside the range: read as written, sign and surrounding blanks allowed.
        "2,     2",
        "16,    16",
        "64,    64",
        "+8,    8",
        "' 16 ', 16",
        // A hand-edited script can carry anything: below the range becomes the minimum...
        "1,     2",
        "0,     2",
        "-3,    2",
        // ...and above it the maximum.
        "65,    64",
        "100,   64",
        // Too long for an int, but still a whole number: above the range, not "not a number".
        "99999999999,   64",
        "-99999999999,  2",
    })
    void parse_scriptDegree_isReadWithinTheRange(String scriptValue, int expected) {
        AttributesImpl attributes = requiredParameters();
        attributes.addAttribute("", "", ATTR_PARALLEL_EXPORT_DEFAULT_DEGREE, "CDATA", scriptValue);
        MigrationConfiguration config = new MigrationConfiguration();

        HANDLER.parse(config, attributes);

        assertThat(config.getParallelExportDefaultDegree()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "[{index}] parallel_export_default_degree=\"{0}\" -> 4")
    @DisplayName("a script degree that is not a whole number falls back to the default of 4")
    @ValueSource(strings = {"abc", "", "   ", "4.5", "1e3", "64abc", "--4"})
    void parse_nonNumericDegree_fallsBackToTheDefault(String scriptValue) {
        AttributesImpl attributes = requiredParameters();
        attributes.addAttribute("", "", ATTR_PARALLEL_EXPORT_DEFAULT_DEGREE, "CDATA", scriptValue);
        MigrationConfiguration config = new MigrationConfiguration();
        // Start from another value, so the default really has to be set rather than left alone.
        config.setParallelExportDefaultDegree(16);

        HANDLER.parse(config, attributes);

        assertThat(config.getParallelExportDefaultDegree())
                .isEqualTo(MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_DEGREE);
    }

    @Test
    @DisplayName("a script saved before parallel export existed keeps the default degree of 4")
    void parse_noDegreeAttribute_keepsTheDefault() {
        MigrationConfiguration config = new MigrationConfiguration();

        HANDLER.parse(config, requiredParameters());

        assertThat(config.getParallelExportDefaultDegree())
                .isEqualTo(MigrationConfiguration.DEFAULT_PARALLEL_EXPORT_DEGREE);
    }

    /** The two attributes the handler reads unconditionally. */
    private static AttributesImpl requiredParameters() {
        AttributesImpl attributes = new AttributesImpl();
        attributes.addAttribute("", "", ATTR_EXPORT_THREAD, "CDATA", "4");
        attributes.addAttribute("", "", ATTR_COMMIT_COUNT, "CDATA", "1000");
        return attributes;
    }
}
