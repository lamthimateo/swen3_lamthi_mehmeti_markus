package com.swen3.batch_service.job;

import com.swen3.batch_service.config.BatchProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/** Moves (or deletes) files after they have been handled, so the next run does not see them again. */
@Component
public class FileArchiver {

    private static final Logger log = LoggerFactory.getLogger(FileArchiver.class);
    private static final DateTimeFormatter PREFIX = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

    private final BatchProperties properties;
    private final Clock clock;

    public FileArchiver(BatchProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** Called after a successful import (or for a file that was imported before). */
    public void archive(Path file) {
        if (properties.deleteProcessed()) {
            try {
                Files.delete(file);
                log.info("Deleted processed file {}", file.getFileName());
            } catch (IOException e) {
                throw new UncheckedIOException("cannot delete " + file, e);
            }
        } else {
            moveTo(properties.archiveDir(), file);
        }
    }

    /** Called for a file that is not a valid access log; it is kept for inspection. */
    public void reject(Path file) {
        moveTo(properties.errorDir(), file);
    }

    private void moveTo(Path directory, Path file) {
        try {
            Files.createDirectories(directory);
            String prefix = PREFIX.format(clock.instant()) + "-";
            Path target = directory.resolve(prefix + file.getFileName());
            // never overwrite: two files with the same name in the same second get a counter
            for (int counter = 1; ; counter++) {
                try {
                    Files.move(file, target);
                    break;
                } catch (FileAlreadyExistsException e) {
                    target = directory.resolve(prefix + counter + "-" + file.getFileName());
                }
            }
            log.info("Moved {} to {}", file.getFileName(), target);
        } catch (IOException e) {
            throw new UncheckedIOException("cannot move " + file + " to " + directory, e);
        }
    }
}
