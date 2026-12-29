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
package com.cubrid.cubridmigration.core.engine.template.writer;

import static com.cubrid.cubridmigration.core.engine.template.TemplateTags.*;

import static java.nio.charset.StandardCharsets.UTF_8;

import com.cubrid.common.log.LogUtil;
import com.cubrid.cubridmigration.core.engine.config.MigrationConfiguration;
import com.cubrid.cubridmigration.core.engine.exception.ErrorMigrationTemplateException;
import com.cubrid.cubridmigration.core.engine.template.writer.node.ConnectionsNodeWriter;
import com.cubrid.cubridmigration.core.engine.template.writer.node.ParametersNodeWriter;
import com.cubrid.cubridmigration.core.engine.template.writer.node.SchemasNodeWriter;
import com.cubrid.cubridmigration.core.engine.template.writer.node.SourceNodeWriter;
import com.cubrid.cubridmigration.core.engine.template.writer.node.TargetFileRepositoryNodeWriter;
import com.cubrid.cubridmigration.core.engine.template.writer.node.TargetNodeWriter;

import org.slf4j.Logger;

import java.io.FileOutputStream;
import java.io.OutputStream;

import javax.xml.stream.XMLOutputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamWriter;

/**
 * Writes migration templates to XML using StAX.
 *
 * <p>This utility class handles serialization of {@link MigrationConfiguration} to an XML file. It
 * focuses solely on writing the configuration data, and does not perform validation or
 * transformation.
 */
public final class MigrationTemplateWriter {

    private static final Logger log = LogUtil.getLogger(MigrationTemplateWriter.class);

    private MigrationTemplateWriter() {}

    public static void save(MigrationConfiguration config, String fileName, boolean saveSchema) {
        // XMLStreamWriter.close() does not close the underlying stream, so it is closed here.
        try (OutputStream out = new FileOutputStream(fileName)) {
            XMLStreamWriter writer = null;
            try {
                XMLOutputFactory factory = XMLOutputFactory.newInstance();
                writer =
                        new IndentingXMLStreamWriter(
                                factory.createXMLStreamWriter(out, UTF_8.name()));

                writer.writeStartDocument(UTF_8.name(), "1.0");
                writer.writeStartElement(TAG_MIGRATION);
                writer.writeAttribute(ATTR_NAME, config.getName());
                writer.writeAttribute(ATTR_VERSION, "11.1.0");
                writer.writeAttribute(ATTR_WIZARD_START_DATE_TIME, config.getWizardStartDateTime());

                new ConnectionsNodeWriter().write(writer, config);
                new SchemasNodeWriter().write(writer, config);
                new TargetFileRepositoryNodeWriter().write(writer, config);
                new SourceNodeWriter().write(writer, config, saveSchema);
                new TargetNodeWriter().write(writer, config);
                new ParametersNodeWriter().write(writer, config);

                writer.writeEndElement(); // </migration>
                writer.writeEndDocument();
            } finally {
                close(writer);
            }
        } catch (Exception e) {
            log.error("Failed to save migration script to file: " + fileName, e);
            throw new ErrorMigrationTemplateException("Failed to save migration script.", e);
        }
    }

    private static void close(XMLStreamWriter writer) {
        if (writer != null) {
            try {
                writer.close();
            } catch (XMLStreamException e) {
                log.error("Error closing XMLStreamWriter", e);
            }
        }
    }
}
