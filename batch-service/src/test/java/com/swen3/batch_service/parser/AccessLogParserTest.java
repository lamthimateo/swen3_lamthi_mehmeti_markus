package com.swen3.batch_service.parser;

import com.swen3.batch_service.entity.AccessAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccessLogParserTest {

    private static final String NS = "xmlns=\"urn:swen3:access-log:1\"";

    @TempDir
    Path dir;

    private AccessLogParser parser;

    @BeforeEach
    void setUp() {
        parser = new AccessLogParser();
    }

    @Test
    void readsAllFieldsOfAnEntry() throws IOException {
        Path file = write("""
                <accessLog %s source="web-portal">
                  <entry>
                    <documentId>42</documentId>
                    <user>alice</user>
                    <action>DOWNLOAD</action>
                    <timestamp>2026-12-29T09:15:03+01:00</timestamp>
                    <clientIp>10.0.0.5</clientIp>
                  </entry>
                </accessLog>""".formatted(NS));

        ParsedAccessLog log = parser.parse(file);

        assertThat(log.sourceSystem()).isEqualTo("web-portal");
        assertThat(log.entries()).containsExactly(new ParsedEntry(
                42L, "alice", AccessAction.DOWNLOAD, Instant.parse("2026-12-29T08:15:03Z"), "10.0.0.5"));
    }

    @Test
    void documentIdAndClientIpAreOptional() throws IOException {
        Path file = write("""
                <accessLog %s source="mobile-app">
                  <entry>
                    <user>bob</user>
                    <action>SEARCH</action>
                    <timestamp>2026-12-29T10:00:00Z</timestamp>
                  </entry>
                </accessLog>""".formatted(NS));

        ParsedEntry entry = parser.parse(file).entries().getFirst();

        assertThat(entry.documentId()).isNull();
        assertThat(entry.clientIp()).isNull();
        assertThat(entry.action()).isEqualTo(AccessAction.SEARCH);
    }

    @Test
    void keepsTheOrderOfTheEntries() throws IOException {
        Path file = write("""
                <accessLog %s source="s">
                  <entry><user>first</user><action>VIEW</action><timestamp>2026-01-01T00:00:00Z</timestamp></entry>
                  <entry><user>second</user><action>VIEW</action><timestamp>2026-01-01T00:00:01Z</timestamp></entry>
                  <entry><user>third</user><action>VIEW</action><timestamp>2026-01-01T00:00:02Z</timestamp></entry>
                </accessLog>""".formatted(NS));

        assertThat(parser.parse(file).entries()).extracting(ParsedEntry::username)
                .containsExactly("first", "second", "third");
    }

    @Test
    void aLogWithoutEntriesIsValid() throws IOException {
        ParsedAccessLog log = parser.parse(write("<accessLog " + NS + " source=\"quiet-day\"/>"));

        assertThat(log.sourceSystem()).isEqualTo("quiet-day");
        assertThat(log.entries()).isEmpty();
    }

    @Test
    void rejectsAnUnknownAction() throws IOException {
        Path file = write(entry("<action>PRINT</action>", "<timestamp>2026-01-01T00:00:00Z</timestamp>"));

        assertThatThrownBy(() -> parser.parse(file))
                .isInstanceOf(InvalidAccessLogException.class)
                .hasMessageContaining("PRINT");
    }

    @Test
    void rejectsATimestampWithoutTimeZone() throws IOException {
        Path file = write(entry("<action>VIEW</action>", "<timestamp>2026-01-01T00:00:00</timestamp>"));

        assertThatThrownBy(() -> parser.parse(file)).isInstanceOf(InvalidAccessLogException.class);
    }

    @Test
    void rejectsADocumentIdBelowOne() throws IOException {
        Path file = write("""
                <accessLog %s source="s">
                  <entry>
                    <documentId>0</documentId>
                    <user>a</user><action>VIEW</action><timestamp>2026-01-01T00:00:00Z</timestamp>
                  </entry>
                </accessLog>""".formatted(NS));

        assertThatThrownBy(() -> parser.parse(file)).isInstanceOf(InvalidAccessLogException.class);
    }

    @Test
    void rejectsAMissingSourceAttribute() throws IOException {
        assertThatThrownBy(() -> parser.parse(write("<accessLog " + NS + "/>")))
                .isInstanceOf(InvalidAccessLogException.class)
                .hasMessageContaining("source");
    }

    @Test
    void rejectsTheWrongNamespace() throws IOException {
        assertThatThrownBy(() -> parser.parse(write("<accessLog source=\"s\"/>")))
                .isInstanceOf(InvalidAccessLogException.class);
    }

    @Test
    void rejectsTextThatIsNotXml() throws IOException {
        assertThatThrownBy(() -> parser.parse(write("this is not xml")))
                .isInstanceOf(InvalidAccessLogException.class);
    }

    @Test
    void rejectsATruncatedFile() throws IOException {
        assertThatThrownBy(() -> parser.parse(write("<accessLog " + NS + " source=\"s\"><entry><user>a</user")))
                .isInstanceOf(InvalidAccessLogException.class);
    }

    @Test
    void doesNotResolveExternalEntities() throws IOException {
        Path secret = Files.writeString(dir.resolve("secret.txt"), "TOP-SECRET");
        Path file = write("""
                <?xml version="1.0"?>
                <!DOCTYPE accessLog [<!ENTITY leak SYSTEM "%s">]>
                <accessLog %s source="&leak;"/>""".formatted(secret.toUri(), NS));

        assertThatThrownBy(() -> parser.parse(file))
                .isInstanceOf(InvalidAccessLogException.class)
                .hasMessageNotContaining("TOP-SECRET");
    }

    @Test
    void aMissingFileIsATemporaryProblemNotAnInvalidLog() {
        assertThatThrownBy(() -> parser.parse(dir.resolve("does-not-exist.xml")))
                .isInstanceOf(UncheckedIOException.class);
    }

    private static String entry(String action, String timestamp) {
        return "<accessLog " + NS + " source=\"s\"><entry><user>a</user>" + action + timestamp + "</entry></accessLog>";
    }

    private Path write(String xml) throws IOException {
        return Files.writeString(dir.resolve("access-log-test.xml"), xml);
    }
}
