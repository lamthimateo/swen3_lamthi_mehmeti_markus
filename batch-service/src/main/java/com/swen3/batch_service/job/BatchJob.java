package com.swen3.batch_service.job;

import com.swen3.batch_service.config.BatchProperties;
import com.swen3.batch_service.parser.AccessLogParser;
import com.swen3.batch_service.parser.InvalidAccessLogException;
import com.swen3.batch_service.parser.ParsedAccessLog;
import com.swen3.batch_service.repository.BatchImportRepository;
import com.swen3.batch_service.service.AccessLogImportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

/**
 * The daily job: finds the access-log files in the input folder, imports each one and archives it.
 *
 * <p>Per file there are four outcomes: imported, duplicate (same content was imported before),
 * rejected (invalid XML or schema violation, moved to the error folder) or failed (a temporary
 * problem such as the database being down; the file stays in the input folder for the next run).
 */
@Component
public class BatchJob {

    private static final Logger log = LoggerFactory.getLogger(BatchJob.class);

    private final BatchProperties properties;
    private final AccessLogParser parser;
    private final AccessLogImportService importService;
    private final BatchImportRepository importRepository;
    private final FileArchiver archiver;
    private final Clock clock;
    private final ReentrantLock running = new ReentrantLock();

    public BatchJob(BatchProperties properties, AccessLogParser parser, AccessLogImportService importService,
                    BatchImportRepository importRepository, FileArchiver archiver, Clock clock) {
        this.properties = properties;
        this.parser = parser;
        this.importService = importService;
        this.importRepository = importRepository;
        this.archiver = archiver;
        this.clock = clock;
    }

    @Scheduled(cron = "${app.batch.cron}", zone = "${app.batch.zone}")
    public void scheduledRun() {
        log.info("Scheduled run started");
        run();
    }

    @EventListener(ApplicationReadyEvent.class)
    public void runOnStartup() {
        if (properties.runOnStartup()) {
            log.info("Run on startup is enabled");
            run();
        }
    }

    /** Processes everything that is waiting in the input folder. Never throws; problems are logged and counted. */
    public RunSummary run() {
        if (!running.tryLock()) {
            log.warn("The previous run is still going, skipping this one");
            return RunSummary.NONE;
        }
        try {
            List<Path> files = findInputFiles();
            log.info("Found {} file(s) matching '{}' in {}", files.size(), properties.filePattern(), properties.inputDir());

            int imported = 0;
            int duplicates = 0;
            int rejected = 0;
            int failed = 0;
            for (Path file : files) {
                switch (processFile(file)) {
                    case IMPORTED -> imported++;
                    case DUPLICATE -> duplicates++;
                    case REJECTED -> rejected++;
                    case FAILED -> failed++;
                }
            }
            RunSummary summary = new RunSummary(imported, duplicates, rejected, failed);
            log.info("Run finished: {} imported, {} duplicate, {} rejected, {} failed", imported, duplicates, rejected, failed);
            return summary;
        } catch (RuntimeException e) {
            log.error("Run aborted: {}", e.toString(), e);
            return RunSummary.NONE;
        } finally {
            running.unlock();
        }
    }

    private enum Outcome { IMPORTED, DUPLICATE, REJECTED, FAILED }

    private Outcome processFile(Path file) {
        String name = file.getFileName().toString();
        try {
            String checksum = sha256(file);
            if (importRepository.existsByChecksum(checksum)) {
                log.warn("{} was imported before (same content), not importing it again", name);
                archiver.archive(file);
                return Outcome.DUPLICATE;
            }

            ParsedAccessLog parsed;
            try {
                parsed = parser.parse(file);
            } catch (InvalidAccessLogException e) {
                log.error("{} is not a valid access log, moving it to the error folder: {}", name, e.getMessage());
                archiver.reject(file);
                return Outcome.REJECTED;
            }

            try {
                importService.importLog(name, checksum, parsed);
            } catch (DataIntegrityViolationException e) {
                // another instance imported the same content between our check and our insert
                log.warn("{} was imported by someone else in the meantime", name);
                archiver.archive(file);
                return Outcome.DUPLICATE;
            }
            archiveAfterImport(file);
            return Outcome.IMPORTED;
        } catch (IOException | RuntimeException e) {
            log.error("Could not process {}, it stays in the input folder: {}", name, e.toString(), e);
            return Outcome.FAILED;
        }
    }

    /** The data is committed at this point; a failing move only means the next run archives it as a duplicate. */
    private void archiveAfterImport(Path file) {
        try {
            archiver.archive(file);
        } catch (RuntimeException e) {
            log.error("{} was imported but could not be archived: {}", file.getFileName(), e.toString());
        }
    }

    private List<Path> findInputFiles() {
        Path directory = properties.inputDir();
        if (!Files.isDirectory(directory)) {
            log.warn("Input folder {} does not exist", directory.toAbsolutePath());
            return List.of();
        }
        Instant newestAllowed = clock.instant().minus(properties.minFileAge());
        List<Path> result = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, properties.filePattern())) {
            for (Path path : stream) {
                if (!Files.isRegularFile(path)) {
                    continue;
                }
                if (Files.getLastModifiedTime(path).toInstant().isAfter(newestAllowed)) {
                    log.info("Skipping {}: modified less than {} ago, it may still be written", path.getFileName(), properties.minFileAge());
                    continue;
                }
                result.add(path);
            }
        } catch (IOException e) {
            log.error("Cannot list {}: {}", directory, e.toString());
            return List.of();
        }
        result.sort(null);   // by name, so the order is the same on every run
        return result;
    }

    private static String sha256(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
