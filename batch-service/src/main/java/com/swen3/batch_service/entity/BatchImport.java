package com.swen3.batch_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

/**
 * One successfully imported file. The unique checksum is what makes the job idempotent: the same
 * file content can never be imported twice, even if it comes back under another name.
 */
@Entity
@Table(name = "batch_imports",
        uniqueConstraints = @UniqueConstraint(name = "uk_batch_imports_checksum", columnNames = "checksum"))
public class BatchImport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String fileName;

    @Column(nullable = false, length = 64)   // hex SHA-256 of the file content
    private String checksum;

    @Column(nullable = false)
    private String sourceSystem;

    @Column(nullable = false)
    private Instant importedAt;

    @Column(nullable = false)
    private int entryCount;

    protected BatchImport() {
        // for JPA
    }

    public BatchImport(String fileName, String checksum, String sourceSystem, Instant importedAt, int entryCount) {
        this.fileName = fileName;
        this.checksum = checksum;
        this.sourceSystem = sourceSystem;
        this.importedAt = importedAt;
        this.entryCount = entryCount;
    }

    public Long getId() {
        return id;
    }

    public String getFileName() {
        return fileName;
    }

    public String getChecksum() {
        return checksum;
    }

    public String getSourceSystem() {
        return sourceSystem;
    }

    public Instant getImportedAt() {
        return importedAt;
    }

    public int getEntryCount() {
        return entryCount;
    }
}
