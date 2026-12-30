package com.swen3.batch_service.job;

import com.swen3.batch_service.config.BatchProperties;
import com.swen3.batch_service.entity.AccessAction;
import com.swen3.batch_service.entity.AccessLogEntry;
import com.swen3.batch_service.entity.BatchImport;
import com.swen3.batch_service.parser.AccessLogParser;
import com.swen3.batch_service.repository.AccessLogEntryRepository;
import com.swen3.batch_service.repository.BatchImportRepository;
import com.swen3.batch_service.service.AccessLogImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The job against a real (in-memory) database and real files in a temporary folder:
 * everything except the scheduler itself.
 */
@DataJpaTest
@Import({AccessLogImportService.class, BatchJobTest.FixedClock.class})
class BatchJobTest {

    private static final Instant NOW = Instant.parse("2026-12-30T01:00:00Z");

    @TestConfiguration
    static class FixedClock {
        @Bean
        Clock clock() {
            return Clock.fixed(NOW, ZoneOffset.UTC);
        }
    }

    private static final String LOG = """
            <accessLog xmlns="urn:swen3:access-log:1" source="web-portal">
              <entry><documentId>1</documentId><user>alice</user><action>VIEW</action><timestamp>2026-12-29T08:00:00Z</timestamp><clientIp>10.0.0.1</clientIp></entry>
              <entry><documentId>2</documentId><user>bob</user><action>DOWNLOAD</action><timestamp>2026-12-29T09:00:00+01:00</timestamp></entry>
              <entry><user>carol</user><action>SEARCH</action><timestamp>2026-12-29T10:00:00Z</timestamp></entry>
            </accessLog>""";

    @TempDir
    Path root;

    @Autowired
    private BatchImportRepository importRepository;

    @Autowired
    private AccessLogEntryRepository entryRepository;

    @Autowired
    private AccessLogImportService importService;

    private Path input;
    private BatchJob job;

    @BeforeEach
    void setUp() throws IOException {
        input = Files.createDirectories(root.resolve("input"));
        job = jobWith(false);
    }

    @Test
    void importsAValidFileAndArchivesIt() throws IOException {
        Path file = logFile("access-log-1.xml", LOG);

        RunSummary summary = job.run();

        assertThat(summary).isEqualTo(new RunSummary(1, 0, 0, 0));
        List<BatchImport> imports = importRepository.findAll();
        assertThat(imports).hasSize(1);
        assertThat(imports.getFirst().getFileName()).isEqualTo("access-log-1.xml");
        assertThat(imports.getFirst().getSourceSystem()).isEqualTo("web-portal");
        assertThat(imports.getFirst().getEntryCount()).isEqualTo(3);
        assertThat(imports.getFirst().getImportedAt()).isEqualTo(NOW);
        assertThat(entryRepository.countByBatchImportId(imports.getFirst().getId())).isEqualTo(3);
        assertThat(file).doesNotExist();
        assertThat(names(root.resolve("archive"))).containsExactly("20261230-010000-access-log-1.xml");
    }

    @Test
    void storesTheValuesOfTheEntries() throws IOException {
        logFile("access-log-1.xml", LOG);

        job.run();

        List<AccessLogEntry> entries = entryRepository.findAll();
        assertThat(entries).extracting(AccessLogEntry::getUsername).containsExactlyInAnyOrder("alice", "bob", "carol");
        AccessLogEntry bob = entries.stream().filter(e -> e.getUsername().equals("bob")).findFirst().orElseThrow();
        assertThat(bob.getAction()).isEqualTo(AccessAction.DOWNLOAD);
        assertThat(bob.getDocumentId()).isEqualTo(2L);
        assertThat(bob.getAccessedAt()).isEqualTo(Instant.parse("2026-12-29T08:00:00Z"));   // 09:00 at +01:00
        AccessLogEntry carol = entries.stream().filter(e -> e.getUsername().equals("carol")).findFirst().orElseThrow();
        assertThat(carol.getDocumentId()).isNull();
        assertThat(carol.getClientIp()).isNull();
    }

    @Test
    void movesAnInvalidFileToTheErrorFolderAndStoresNothing() throws IOException {
        logFile("access-log-bad.xml", LOG.replace("VIEW", "PRINT"));

        RunSummary summary = job.run();

        assertThat(summary).isEqualTo(new RunSummary(0, 0, 1, 0));
        assertThat(importRepository.count()).isZero();
        assertThat(entryRepository.count()).isZero();
        assertThat(names(root.resolve("error"))).containsExactly("20261230-010000-access-log-bad.xml");
        assertThat(names(input)).isEmpty();
    }

    @Test
    void oneBadFileDoesNotStopTheOthers() throws IOException {
        logFile("access-log-1-bad.xml", "not xml at all");
        logFile("access-log-2-good.xml", LOG);

        RunSummary summary = job.run();

        assertThat(summary).isEqualTo(new RunSummary(1, 0, 1, 0));
        assertThat(importRepository.count()).isEqualTo(1);
    }

    @Test
    void doesNotImportTheSameContentTwice() throws IOException {
        logFile("access-log-1.xml", LOG);
        job.run();
        logFile("access-log-copy.xml", LOG);   // same bytes, another name

        RunSummary summary = job.run();

        assertThat(summary).isEqualTo(new RunSummary(0, 1, 0, 0));
        assertThat(importRepository.count()).isEqualTo(1);
        assertThat(entryRepository.count()).isEqualTo(3);
        assertThat(names(input)).isEmpty();
        assertThat(names(root.resolve("archive"))).hasSize(2);
    }

    @Test
    void ignoresFilesThatDoNotMatchThePattern() throws IOException {
        logFile("notes.txt", LOG);
        logFile("access-log-1.csv", LOG);
        logFile("other-2026.xml", LOG);

        RunSummary summary = job.run();

        assertThat(summary.total()).isZero();
        assertThat(names(input)).containsExactlyInAnyOrder("notes.txt", "access-log-1.csv", "other-2026.xml");
    }

    @Test
    void skipsFilesThatWereModifiedJustNow() throws IOException {
        Path young = logFile("access-log-young.xml", LOG);
        Files.setLastModifiedTime(young, FileTime.from(NOW.minusSeconds(1)));    // minFileAge is 5 seconds
        Path old = logFile("access-log-old.xml", LOG.replace("alice", "zoe"));
        Files.setLastModifiedTime(old, FileTime.from(NOW.minusSeconds(10)));

        RunSummary summary = job.run();

        assertThat(summary).isEqualTo(new RunSummary(1, 0, 0, 0));
        assertThat(names(input)).containsExactly("access-log-young.xml");
    }

    @Test
    void deletesProcessedFilesWhenConfigured() throws IOException {
        BatchJob deletingJob = jobWith(true);
        logFile("access-log-1.xml", LOG);

        deletingJob.run();

        assertThat(importRepository.count()).isEqualTo(1);
        assertThat(names(input)).isEmpty();
        assertThat(root.resolve("archive")).doesNotExist();
    }

    @Test
    void aMissingInputFolderIsNotAnError() {
        BatchJob jobWithoutFolder = new BatchJob(properties(root.resolve("nope"), false), new AccessLogParser(),
                importService, importRepository, new FileArchiver(properties(root.resolve("nope"), false), clock()), clock());

        assertThat(jobWithoutFolder.run().total()).isZero();
    }

    private BatchJob jobWith(boolean deleteProcessed) {
        BatchProperties properties = properties(input, deleteProcessed);
        return new BatchJob(properties, new AccessLogParser(), importService, importRepository,
                new FileArchiver(properties, clock()), clock());
    }

    private BatchProperties properties(Path inputDir, boolean deleteProcessed) {
        return new BatchProperties("-", "UTC", inputDir, root.resolve("archive"), root.resolve("error"),
                "access-log-*.xml", deleteProcessed, Duration.ofSeconds(5), false);
    }

    private static Clock clock() {
        return Clock.fixed(NOW, ZoneOffset.UTC);
    }

    /** Writes a file and makes it look old enough for the job to pick it up. */
    private Path logFile(String name, String content) throws IOException {
        Path file = Files.writeString(input.resolve(name), content);
        Files.setLastModifiedTime(file, FileTime.from(NOW.minusSeconds(3600)));
        return file;
    }

    private static List<String> names(Path directory) throws IOException {
        if (!Files.exists(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }
}
