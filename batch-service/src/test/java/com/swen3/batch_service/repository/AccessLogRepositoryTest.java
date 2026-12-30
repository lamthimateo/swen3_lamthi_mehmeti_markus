package com.swen3.batch_service.repository;

import com.swen3.batch_service.entity.AccessAction;
import com.swen3.batch_service.entity.AccessLogEntry;
import com.swen3.batch_service.entity.BatchImport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** In-memory H2 instead of PostgreSQL, like the repository tests of swen3rest. */
@DataJpaTest
class AccessLogRepositoryTest {

    private static final Instant WHEN = Instant.parse("2026-12-29T08:00:00Z");

    @Autowired
    private BatchImportRepository importRepository;

    @Autowired
    private AccessLogEntryRepository entryRepository;

    @Test
    void savesAnImportWithItsEntries() {
        BatchImport batchImport = importRepository.save(newImport("a.xml", "checksum-a", 2));
        entryRepository.saveAll(List.of(
                new AccessLogEntry(batchImport, 1L, "alice", AccessAction.VIEW, WHEN, "10.0.0.1"),
                new AccessLogEntry(batchImport, null, "bob", AccessAction.SEARCH, WHEN, null)));

        assertThat(batchImport.getId()).isNotNull();
        assertThat(entryRepository.countByBatchImportId(batchImport.getId())).isEqualTo(2);
    }

    @Test
    void countsOnlyTheEntriesOfTheGivenImport() {
        BatchImport first = importRepository.save(newImport("a.xml", "checksum-a", 1));
        BatchImport second = importRepository.save(newImport("b.xml", "checksum-b", 1));
        entryRepository.save(new AccessLogEntry(first, 1L, "alice", AccessAction.VIEW, WHEN, null));
        entryRepository.save(new AccessLogEntry(second, 1L, "bob", AccessAction.VIEW, WHEN, null));
        entryRepository.save(new AccessLogEntry(second, 2L, "bob", AccessAction.DELETE, WHEN, null));

        assertThat(entryRepository.countByBatchImportId(first.getId())).isEqualTo(1);
        assertThat(entryRepository.countByBatchImportId(second.getId())).isEqualTo(2);
    }

    @Test
    void knowsWhichChecksumsWereImported() {
        importRepository.save(newImport("a.xml", "checksum-a", 0));

        assertThat(importRepository.existsByChecksum("checksum-a")).isTrue();
        assertThat(importRepository.existsByChecksum("checksum-other")).isFalse();
    }

    @Test
    void theSameChecksumCannotBeImportedTwice() {
        importRepository.saveAndFlush(newImport("a.xml", "checksum-a", 0));

        assertThatThrownBy(() -> importRepository.saveAndFlush(newImport("copy-of-a.xml", "checksum-a", 0)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private static BatchImport newImport(String fileName, String checksum, int entryCount) {
        return new BatchImport(fileName, checksum, "web-portal", WHEN, entryCount);
    }
}
