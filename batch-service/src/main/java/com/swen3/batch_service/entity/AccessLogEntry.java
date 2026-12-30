package com.swen3.batch_service.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * One access of a document by a user, as reported by an external system.
 * {@code documentId} is a plain number, not a foreign key: the log may mention documents that
 * were deleted since, and the batch service must not depend on the documents table.
 */
@Entity
@Table(name = "access_log_entries")
public class AccessLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "import_id", nullable = false)
    private BatchImport batchImport;

    private Long documentId;                 // null for actions without a document, e.g. SEARCH

    @Column(nullable = false, length = 100)
    private String username;

    @Enumerated(EnumType.STRING)             // text in the database, so reordering the enum is safe
    @Column(nullable = false, length = 20)
    private AccessAction action;

    @Column(nullable = false)
    private Instant accessedAt;

    @Column(length = 45)                     // long enough for an IPv6 address
    private String clientIp;

    protected AccessLogEntry() {
        // for JPA
    }

    public AccessLogEntry(BatchImport batchImport, Long documentId, String username, AccessAction action,
                          Instant accessedAt, String clientIp) {
        this.batchImport = batchImport;
        this.documentId = documentId;
        this.username = username;
        this.action = action;
        this.accessedAt = accessedAt;
        this.clientIp = clientIp;
    }

    public Long getId() {
        return id;
    }

    public BatchImport getBatchImport() {
        return batchImport;
    }

    public Long getDocumentId() {
        return documentId;
    }

    public String getUsername() {
        return username;
    }

    public AccessAction getAction() {
        return action;
    }

    public Instant getAccessedAt() {
        return accessedAt;
    }

    public String getClientIp() {
        return clientIp;
    }
}
