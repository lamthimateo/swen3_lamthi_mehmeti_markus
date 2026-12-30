package com.swen3.batch_service.repository;

import com.swen3.batch_service.entity.BatchImport;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BatchImportRepository extends JpaRepository<BatchImport, Long> {

    boolean existsByChecksum(String checksum);
}
