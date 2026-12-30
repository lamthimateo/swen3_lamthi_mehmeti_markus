package com.swen3.batch_service.job;

import com.swen3.batch_service.config.BatchProperties;
import com.swen3.batch_service.parser.AccessLogParser;
import com.swen3.batch_service.parser.ParsedAccessLog;
import com.swen3.batch_service.repository.BatchImportRepository;
import com.swen3.batch_service.service.AccessLogImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataIntegrityViolationException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** What the job does when the database misbehaves; the import service is replaced by a mock. */
class BatchJobFailureTest {

    private static final Instant NOW = Instant.parse("2026-12-30T01:00:00Z");
    private static final String LOG = """
            <accessLog xmlns="urn:swen3:access-log:1" source="web-portal">
              <entry><user>alice</user><action>VIEW</action><timestamp>2026-12-29T08:00:00Z</timestamp></entry>
            </accessLog>""";

    @TempDir
    Path root;

    private final AccessLogImportService importService = mock(AccessLogImportService.class);
    private final BatchImportRepository importRepository = mock(BatchImportRepository.class);
    private BatchJob job;
    private Path file;

    @BeforeEach
    void setUp() throws IOException {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        BatchProperties properties = new BatchProperties("-", "UTC", root.resolve("input"), root.resolve("archive"),
                root.resolve("error"), "access-log-*.xml", false, Duration.ofSeconds(5), false);
        job = new BatchJob(properties, new AccessLogParser(), importService, importRepository,
                new FileArchiver(properties, clock), clock);
        Files.createDirectories(root.resolve("input"));
        file = Files.writeString(root.resolve("input/access-log-1.xml"), LOG);
        Files.setLastModifiedTime(file, FileTime.from(NOW.minusSeconds(3600)));
    }

    @Test
    void aDatabaseFailureLeavesTheFileInTheInputFolderForTheNextRun() {
        when(importService.importLog(anyString(), anyString(), any(ParsedAccessLog.class)))
                .thenThrow(new IllegalStateException("database is down"));

        RunSummary summary = job.run();

        assertThat(summary).isEqualTo(new RunSummary(0, 0, 0, 1));
        assertThat(file).exists();
        assertThat(root.resolve("archive")).doesNotExist();
        assertThat(root.resolve("error")).doesNotExist();
    }

    @Test
    void aRaceWithAnotherInstanceCountsAsDuplicateAndArchivesTheFile() {
        when(importService.importLog(anyString(), anyString(), any(ParsedAccessLog.class)))
                .thenThrow(new DataIntegrityViolationException("uk_batch_imports_checksum"));

        RunSummary summary = job.run();

        assertThat(summary).isEqualTo(new RunSummary(0, 1, 0, 0));
        assertThat(file).doesNotExist();
        assertThat(root.resolve("archive")).isDirectory();
    }

    @Test
    void aFailingDuplicateCheckDoesNotCrashTheRun() {
        when(importRepository.existsByChecksum(anyString())).thenThrow(new IllegalStateException("database is down"));

        RunSummary summary = job.run();

        assertThat(summary).isEqualTo(new RunSummary(0, 0, 0, 1));
        assertThat(file).exists();
    }
}
