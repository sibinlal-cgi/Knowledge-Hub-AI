package com.marvin.onboarding_backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Stores metadata for every uploaded document.
 *
 * One row per document upload.
 * Version increments when same filename re-uploaded with different content.
 * Duplicate uploads (same checksum) are rejected before this is created.
 *
 * Table: document_metadata
 */
@Entity
@Table(name = "document_metadata", indexes = {
        @Index(name = "idx_doc_document_id", columnList = "document_id", unique = true),
        @Index(name = "idx_doc_checksum",    columnList = "checksum"),
        @Index(name = "idx_doc_name",        columnList = "document_name")
})
public class DocumentMetadata {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * UUID assigned on first upload of a filename.
     * Stays the same across all versions of the same document.
     * Links to document_chunks and vector_documents tables.
     */
    @Column(name = "document_id", nullable = false, unique = true, length = 36)
    private String documentId;

    /**
     * Original filename of the uploaded document.
     * Named "documentName" to match your lead's entity spec.
     */
    @Column(name = "document_name", nullable = false)
    private String documentName;

    /**
     * Version number. Starts at 1.
     * Increments each time same filename is re-uploaded with different content.
     */
    @Column(nullable = false)
    private Integer version;

    /**
     * SHA-256 hex of the raw file bytes.
     * Used to detect duplicate uploads.
     * Two files with same checksum are identical — reject the second.
     */
    @Column(nullable = false, length = 64)
    private String checksum;

    @Column(nullable = false)
    private Long fileSize;

    /**
     * PROCESSING → being chunked/embedded right now
     * READY      → fully ingested, available in chatbot
     * FAILED     → ingestion failed, check logs
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DocumentStatus status;

    @Column(nullable = false)
    private LocalDateTime uploadedAt;

    @Column
    private LocalDateTime completedAt;

    public enum DocumentStatus {
        PROCESSING, READY, FAILED
    }

    public DocumentMetadata() {}

    public void setVersion(Integer version)         { this.version = version; }
    public void setChecksum(String checksum)         { this.checksum = checksum; }
    public void setFileSize(Long fileSize)           { this.fileSize = fileSize; }
    public void setUploadedAt(LocalDateTime t)       { this.uploadedAt = t; }

    public DocumentMetadata(String documentId, String documentName,
                            String checksum, Integer version, Long fileSize) {
        this.documentId   = documentId;
        this.documentName = documentName;
        this.checksum     = checksum;
        this.version      = version;
        this.fileSize     = fileSize;
        this.status       = DocumentStatus.PROCESSING;
        this.uploadedAt   = LocalDateTime.now();
    }

    // ── Getters & Setters ─────────────────────────────────────────────────────
    public Long getId()                       { return id; }
    public String getDocumentId()             { return documentId; }
    public String getDocumentName()           { return documentName; }
    public Integer getVersion()               { return version; }
    public String getChecksum()               { return checksum; }
    public Long getFileSize()                 { return fileSize; }
    public DocumentStatus getStatus()         { return status; }
    public void setStatus(DocumentStatus s)   { this.status = s; }
    public LocalDateTime getUploadedAt()      { return uploadedAt; }
    public LocalDateTime getCompletedAt()     { return completedAt; }
    public void setCompletedAt(LocalDateTime t) { this.completedAt = t; }
}