package com.swen3.batch_service.service;

import com.swen3.batch_service.entity.AccessLogEntry;
import com.swen3.batch_service.entity.BatchImport;
import com.swen3.batch_service.parser.ParsedAccessLog;
import com.swen3.batch_service.parser.ParsedEntry;
import com.swen3.batch_service.repository.AccessLogEntryRepository;
import com.swen3.batch_service.repository.BatchImportRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;

/** Writes one parsed file to the database. All of it or nothing: a file is never half imported. */
@Service
public class AccessLogImportService {

    private static final Logger log = LoggerFactory.getLogger(AccessLogImportService.class);

    private final BatchImportRepository importRepository;
    private final AccessLogEntryRepository entryRepository;
    private final Clock clock;

    public AccessLogImportService(BatchImportRepository importRepository,
                                  AccessLogEntryRepository entryRepository,
                                  Clock clock) {
        this.importRepository = importRepository;
        this.entryRepository = entryRepository;
        this.clock = clock;
    }

    @Transactional
    public BatchImport importLog(String fileName, String checksum, ParsedAccessLog parsed) {
        BatchImport batchImport = importRepository.save(
                new BatchImport(fileName, checksum, parsed.sourceSystem(), clock.instant(), parsed.entries().size()));

        List<AccessLogEntry> entries = parsed.entries().stream()
                .map(entry -> toEntity(batchImport, entry))
                .toList();
        entryRepository.saveAll(entries);

        log.info("Imported {} entries from {} (source {})", entries.size(), fileName, parsed.sourceSystem());
        return batchImport;
    }

    private static AccessLogEntry toEntity(BatchImport batchImport, ParsedEntry entry) {
        return new AccessLogEntry(batchImport, entry.documentId(), entry.username(), entry.action(),
                entry.timestamp(), entry.clientIp());
    }
}
