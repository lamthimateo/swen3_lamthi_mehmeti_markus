package com.swen3.batch_service.repository;

import com.swen3.batch_service.entity.AccessLogEntry;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccessLogEntryRepository extends JpaRepository<AccessLogEntry, Long> {

    long countByBatchImportId(Long batchImportId);
}
