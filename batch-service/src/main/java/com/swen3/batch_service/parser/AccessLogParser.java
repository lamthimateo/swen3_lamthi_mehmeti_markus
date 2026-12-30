package com.swen3.batch_service.parser;

import com.swen3.batch_service.entity.AccessAction;
import org.springframework.stereotype.Component;
import org.xml.sax.SAXException;

import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.transform.stax.StAXSource;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads an access-log file in two passes: first it is validated against {@code access-log.xsd}, then
 * it is read with a streaming parser. Both passes use a parser with DTDs and external entities
 * switched off, because the files come from outside the system.
 */
@Component
public class AccessLogParser {

    private static final String SCHEMA_RESOURCE = "/access-log.xsd";

    private final Schema schema;

    public AccessLogParser() {
        this.schema = loadSchema();
    }

    /**
     * @throws InvalidAccessLogException if the file is not well-formed XML or does not match the schema
     * @throws UncheckedIOException      if the file cannot be read at all (temporary problem)
     */
    public ParsedAccessLog parse(Path file) {
        validate(file);
        return read(file);
    }

    private void validate(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            XMLStreamReader reader = newInputFactory().createXMLStreamReader(in);
            try {
                Validator validator = schema.newValidator();
                validator.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
                validator.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                validator.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
                validator.validate(new StAXSource(reader));
            } finally {
                reader.close();
            }
        } catch (SAXException | XMLStreamException e) {
            throw new InvalidAccessLogException("not a valid access log: " + rootMessage(e), e);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }

    private ParsedAccessLog read(Path file) {
        try (InputStream in = Files.newInputStream(file)) {
            XMLStreamReader reader = newInputFactory().createXMLStreamReader(in);
            try {
                return readEntries(reader);
            } finally {
                reader.close();
            }
        } catch (XMLStreamException | RuntimeException e) {
            if (e instanceof InvalidAccessLogException invalid) {
                throw invalid;
            }
            throw new InvalidAccessLogException("cannot read access log: " + rootMessage(e), e);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot read " + file, e);
        }
    }

    private static ParsedAccessLog readEntries(XMLStreamReader reader) throws XMLStreamException {
        String source = null;
        List<ParsedEntry> entries = new ArrayList<>();
        EntryFields fields = null;

        while (reader.hasNext()) {
            int event = reader.next();
            if (event == XMLStreamConstants.START_ELEMENT) {
                switch (reader.getLocalName()) {
                    case "accessLog" -> source = reader.getAttributeValue(null, "source");
                    case "entry" -> fields = new EntryFields();
                    case "documentId" -> fields.documentId = parseLong(reader.getElementText());
                    case "user" -> fields.user = reader.getElementText().trim();
                    case "action" -> fields.action = parseAction(reader.getElementText());
                    case "timestamp" -> fields.timestamp = parseTimestamp(reader.getElementText());
                    case "clientIp" -> fields.clientIp = reader.getElementText().trim();
                    default -> throw new InvalidAccessLogException("unexpected element <" + reader.getLocalName() + ">");
                }
            } else if (event == XMLStreamConstants.END_ELEMENT && "entry".equals(reader.getLocalName())) {
                entries.add(new ParsedEntry(fields.documentId, fields.user, fields.action, fields.timestamp, fields.clientIp));
                fields = null;
            }
        }
        if (source == null) {
            throw new InvalidAccessLogException("missing source attribute");
        }
        return new ParsedAccessLog(source.trim(), List.copyOf(entries));
    }

    private static Long parseLong(String text) {
        try {
            return Long.valueOf(text.trim());
        } catch (NumberFormatException e) {
            throw new InvalidAccessLogException("invalid documentId '" + text + "'", e);
        }
    }

    private static AccessAction parseAction(String text) {
        try {
            return AccessAction.valueOf(text.trim());
        } catch (IllegalArgumentException e) {
            throw new InvalidAccessLogException("invalid action '" + text + "'", e);
        }
    }

    private static Instant parseTimestamp(String text) {
        try {
            return OffsetDateTime.parse(text.trim()).toInstant();
        } catch (DateTimeParseException e) {
            throw new InvalidAccessLogException("invalid timestamp '" + text + "'", e);
        }
    }

    /** The parser wraps its complaint in several exceptions; the innermost message is the readable one. */
    private static String rootMessage(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage();
        return message == null ? root.getClass().getSimpleName() : message.replaceAll("\\s+", " ").trim();
    }

    private static XMLInputFactory newInputFactory() {
        XMLInputFactory factory = XMLInputFactory.newInstance();
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
        return factory;
    }

    private static Schema loadSchema() {
        try (InputStream in = AccessLogParser.class.getResourceAsStream(SCHEMA_RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(SCHEMA_RESOURCE + " is missing from the classpath");
            }
            SchemaFactory factory = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setProperty(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newSchema(new StreamSource(in));
        } catch (IOException | SAXException e) {
            throw new IllegalStateException("cannot load " + SCHEMA_RESOURCE, e);
        }
    }

    /** Collects the child elements of one {@code <entry>} while the file is streamed. */
    private static final class EntryFields {
        Long documentId;
        String user;
        AccessAction action;
        Instant timestamp;
        String clientIp;
    }
}
