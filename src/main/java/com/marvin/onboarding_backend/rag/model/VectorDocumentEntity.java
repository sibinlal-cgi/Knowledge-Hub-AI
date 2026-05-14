package com.marvin.onboarding_backend.rag.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Stores embeddings for each document chunk.
 *
 * CHANGES FROM ORIGINAL:
 * - Added documentId (links to document_metadata)
 * - Added chunkId (links to document_chunks)
 * - Added version (for filtering by latest version)
 * - Kept source (filename) for backward compatibility with retrieval
 * - Kept contentHash for backward compatibility
 */
@Entity
@Table(name = "vector_documents", indexes = {
        @Index(name = "idx_vector_source",      columnList = "source"),
        @Index(name = "idx_vector_document_id", columnList = "document_id"),
        @Index(name = "idx_vector_chunk_id",    columnList = "chunk_id")
})
public class VectorDocumentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // ── Links ─────────────────────────────────────────────────────────────────
    @Column(name = "document_id", length = 36)
    private String documentId;

    @Column(name = "chunk_id")
    private Long chunkId;

    @Column(nullable = false)
    private Integer version;

    // ── Existing fields (kept for backward compatibility) ─────────────────────
    @Column(nullable = false)
    private String source;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String chunkText;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String embeddingJson;

    @Column(nullable = false, length = 32)
    private String contentHash;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    // ── Constructors ──────────────────────────────────────────────────────────

    public VectorDocumentEntity() {}

    /**
     * Constructor for new upload-based ingestion.
     */
    public VectorDocumentEntity(String documentId, Long chunkId, Integer version,
                                String source, String chunkText,
                                String embeddingJson, String contentHash) {
        this.documentId   = documentId;
        this.chunkId      = chunkId;
        this.version      = version;
        this.source       = source;
        this.chunkText    = chunkText;
        this.embeddingJson= embeddingJson;
        this.contentHash  = contentHash;
        this.createdAt    = LocalDateTime.now();
    }

    /**
     * Constructor for backward-compatible folder-based ingestion.
     * documentId and chunkId will be null for old entries.
     */
    public VectorDocumentEntity(String source, String chunkText,
                                String embeddingJson, String contentHash) {
        this.source        = source;
        this.chunkText     = chunkText;
        this.embeddingJson = embeddingJson;
        this.contentHash   = contentHash;
        this.version       = 1;
        this.createdAt     = LocalDateTime.now();
    }

    // ── Getters & Setters ─────────────────────────────────────────────────────
    public Long getId()              { return id; }
    public String getDocumentId()    { return documentId; }
    public Long getChunkId()         { return chunkId; }
    public Integer getVersion()      { return version; }
    public String getSource()        { return source; }
    public String getChunkText()     { return chunkText; }
    public String getEmbeddingJson() { return embeddingJson; }
    public String getContentHash()   { return contentHash; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}