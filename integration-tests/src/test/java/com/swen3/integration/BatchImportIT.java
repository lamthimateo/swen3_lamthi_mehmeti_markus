package com.swen3.integration;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * User story: "An external system drops its daily access-log XML into the input folder; the batch
 * service imports it into PostgreSQL and archives the file."
 *
 * <p>The stack must run with docker-compose.it.yml, which makes the batch service check the folder every
 * few seconds instead of once a day at 01:00 (see the README).
 */
class BatchImportIT {

    private static final String XML_HEAD = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n";

    @Test
    void validFileIsImportedIntoTheDatabaseAndArchived() throws Exception {
        String id = UUID.randomUUID().toString();
        String fileName = "access-log-it-" + id + ".xml";
        String source = "it-" + id;
        drop(fileName, XML_HEAD + """
                <accessLog xmlns="urn:swen3:access-log:1" source="%s">
                  <entry>
                    <documentId>7</documentId><user>alice</user><action>VIEW</action>
                    <timestamp>2026-12-29T08:00:00Z</timestamp><clientIp>10.0.0.1</clientIp>
                  </entry>
                  <entry>
                    <documentId>7</documentId><user>bob</user><action>DOWNLOAD</action>
                    <timestamp>2026-12-29T09:00:00+01:00</timestamp>
                  </entry>
                  <entry>
                    <user>carol</user><action>SEARCH</action>
                    <timestamp>2026-12-29T10:00:00Z</timestamp>
                  </entry>
                </accessLog>
                """.formatted(source));

        long importId = Await.until("the batch service to import " + fileName + " (is the stack running with docker-compose.it.yml?)",
                () -> query("SELECT id FROM batch_imports WHERE file_name = ?", fileName, rs -> rs.next() ? Optional.of(rs.getLong(1)) : Optional.<Long>empty()));

        query("SELECT entry_count, source_system FROM batch_imports WHERE id = ?", importId, rs -> {
            assertThat(rs.next()).isTrue();
            assertThat(rs.getInt("entry_count")).isEqualTo(3);
            assertThat(rs.getString("source_system")).isEqualTo(source);
            return Optional.of(true);
        });
        assertThat(count("SELECT count(*) FROM access_log_entries WHERE import_id = ?", importId)).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM access_log_entries WHERE import_id = ? AND document_id IS NULL AND action = 'SEARCH'", importId)).isEqualTo(1);

        // 09:00 at +01:00 must be stored as 08:00 UTC
        Instant bobsAccess = query("SELECT accessed_at FROM access_log_entries WHERE import_id = ? AND username = 'bob'", importId,
                rs -> rs.next() ? Optional.of(rs.getObject(1, OffsetDateTime.class).toInstant()) : Optional.<Instant>empty()).orElseThrow();
        assertThat(bobsAccess).isEqualTo(Instant.parse("2026-12-29T08:00:00Z"));

        assertThat(Env.BATCH_DIR.resolve("input").resolve(fileName)).doesNotExist();
        assertThat(archived(Env.BATCH_DIR.resolve("archive"), fileName)).as("file in the archive folder").isTrue();
    }

    @Test
    void invalidFileIsMovedToTheErrorFolderAndNothingIsImported() throws Exception {
        String fileName = "access-log-it-bad-" + UUID.randomUUID() + ".xml";
        drop(fileName, XML_HEAD + """
                <accessLog xmlns="urn:swen3:access-log:1" source="it-bad">
                  <entry>
                    <documentId>1</documentId><user>alice</user><action>PRINT</action>
                    <timestamp>2026-12-29T08:00:00Z</timestamp>
                  </entry>
                </accessLog>
                """);

        Await.until(fileName + " to be moved to the error folder (is the stack running with docker-compose.it.yml?)",
                () -> archived(Env.BATCH_DIR.resolve("error"), fileName) ? Optional.of(true) : Optional.empty());

        assertThat(Env.BATCH_DIR.resolve("input").resolve(fileName)).doesNotExist();
        assertThat(count("SELECT count(*) FROM batch_imports WHERE file_name = ?", fileName)).isZero();
    }

    /** Writes next to the target under a name the batch pattern ignores, then renames, so the job never sees half a file. */
    private static void drop(String fileName, String content) throws IOException {
        Path input = Files.createDirectories(Env.BATCH_DIR.resolve("input"));
        Path partial = input.resolve(fileName + ".part");
        Files.writeString(partial, content, StandardCharsets.UTF_8);
        Files.move(partial, input.resolve(fileName), StandardCopyOption.ATOMIC_MOVE);
    }

    /** The batch service prefixes archived files with a timestamp, so look for a name that ends with the original. */
    private static boolean archived(Path folder, String fileName) {
        if (!Files.isDirectory(folder)) {
            return false;
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.anyMatch(p -> p.getFileName().toString().endsWith("-" + fileName));
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long count(String sql, Object parameter) {
        return query(sql, parameter, rs -> {
            rs.next();
            return Optional.of(rs.getLong(1));
        }).orElseThrow();
    }

    private interface ResultReader<T> {
        Optional<T> read(ResultSet rs) throws SQLException;
    }

    /** Unchecked on purpose: Await keeps retrying on a RuntimeException (e.g. while PostgreSQL is not reachable yet). */
    private static <T> Optional<T> query(String sql, Object parameter, ResultReader<T> reader) {
        try (Connection connection = DriverManager.getConnection(Env.DB_URL, Env.DB_USER, Env.DB_PASSWORD);
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, parameter);
            try (ResultSet rs = statement.executeQuery()) {
                return reader.read(rs);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("database query failed: " + e.getMessage(), e);
        }
    }
}
