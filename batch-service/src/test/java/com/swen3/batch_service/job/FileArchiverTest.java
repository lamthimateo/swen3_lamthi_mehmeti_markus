package com.swen3.batch_service.job;

import com.swen3.batch_service.config.BatchProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class FileArchiverTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-30T01:00:05Z"), ZoneOffset.UTC);

    @TempDir
    Path root;

    @Test
    void archiveMovesTheFileAndAddsATimestampPrefix() throws IOException {
        FileArchiver archiver = archiver(false);
        Path file = file("access-log-1.xml");

        archiver.archive(file);

        assertThat(file).doesNotExist();
        assertThat(names(root.resolve("archive"))).containsExactly("20261230-010005-access-log-1.xml");
    }

    @Test
    void archiveCreatesTheArchiveFolderWhenItIsMissing() throws IOException {
        FileArchiver archiver = archiver(false);

        archiver.archive(file("access-log-1.xml"));

        assertThat(root.resolve("archive")).isDirectory();
    }

    @Test
    void archiveDeletesTheFileWhenConfigured() throws IOException {
        FileArchiver archiver = archiver(true);
        Path file = file("access-log-1.xml");

        archiver.archive(file);

        assertThat(file).doesNotExist();
        assertThat(root.resolve("archive")).doesNotExist();
    }

    @Test
    void rejectMovesTheFileToTheErrorFolderEvenWhenDeletingIsConfigured() throws IOException {
        FileArchiver archiver = archiver(true);

        archiver.reject(file("access-log-bad.xml"));

        assertThat(names(root.resolve("error"))).containsExactly("20261230-010005-access-log-bad.xml");
    }

    @Test
    void neverOverwritesAnEarlierFileWithTheSameName() throws IOException {
        FileArchiver archiver = archiver(false);
        Path first = file("access-log-1.xml");
        Files.writeString(first, "first");
        archiver.archive(first);
        Path second = file("access-log-1.xml");
        Files.writeString(second, "second");

        archiver.archive(second);

        assertThat(names(root.resolve("archive")))
                .containsExactly("20261230-010005-1-access-log-1.xml", "20261230-010005-access-log-1.xml");
        assertThat(Files.readString(root.resolve("archive/20261230-010005-access-log-1.xml"))).isEqualTo("first");
        assertThat(Files.readString(root.resolve("archive/20261230-010005-1-access-log-1.xml"))).isEqualTo("second");
    }

    private FileArchiver archiver(boolean deleteProcessed) {
        BatchProperties properties = new BatchProperties("-", "UTC", root.resolve("input"),
                root.resolve("archive"), root.resolve("error"), "access-log-*.xml",
                deleteProcessed, Duration.ZERO, false);
        return new FileArchiver(properties, CLOCK);
    }

    private Path file(String name) throws IOException {
        Path input = Files.createDirectories(root.resolve("input"));
        return Files.writeString(input.resolve(name), "<x/>");
    }

    private static List<String> names(Path directory) throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }
}
