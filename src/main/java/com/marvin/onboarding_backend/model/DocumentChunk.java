package com.marvin.onboarding_backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Stores each text chunk of an uploaded document.
 *
 * WHY PERSIST CHUNKS:
 * - Debugging: see exactly what was chunked
 * - Audit: trace which chunk an answer came from
 * - Deduplication: reuse embeddings for unchanged chunks
 * - Selective re-embedding: only re-embed changed chunks
 *
 * Table: document_chunks
 */
@Entity
@Table(name = "document_chunks", indexes = {
        @Index(name = "idx_chunk_document_id",  columnList = "document_id"),
        @Index(name = "idx_chunk_checksum",     columnList = "chunk_checksum"),
        @Index(name = "idx_chunk_doc_version",  columnList = "document_id, version")
})
public class DocumentChunk {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * Links to document_metadata.document_id.
     * UUID of the parent document.
     */
    @Column(name = "document_id", nullable = false, length = 36)
    private String documentId;

    /**
     * Version of the document this chunk belongs to.
     * Matches document_metadata.version.
     */
    @Column(nullable = false)
    private Integer version;

    /**
     * Position of this chunk in the document (0-based).
     * Used for ordering and debugging.
     */
    @Column(nullable = false)
    private Integer chunkIndex;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String chunkText;

    /**
     * SHA-256 of the chunk text.
     * Used to detect duplicate chunks across document versions.
     * If same chunk exists in v1 and v2, embedding is reused — no API call.
     */
    @Column(name = "chunk_checksum", nullable = false, length = 64)
    private String chunkChecksum;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public DocumentChunk() {}

    public DocumentChunk(String documentId, Integer version,
                         Integer chunkIndex, String chunkText,
                         String chunkChecksum) {
        this.documentId    = documentId;
        this.version       = version;
        this.chunkIndex    = chunkIndex;
        this.chunkText     = chunkText;
        this.chunkChecksum = chunkChecksum;
        this.createdAt     = LocalDateTime.now();
    }

    public Long getId()              { return id; }
    public String getDocumentId()    { return documentId; }
    public Integer getVersion()      { return version; }
    public Integer getChunkIndex()   { return chunkIndex; }
    public String getChunkText()     { return chunkText; }
    public String getChunkChecksum() { return chunkChecksum; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}