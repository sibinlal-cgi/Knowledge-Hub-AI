package com.marvin.onboarding_backend.rag.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * JPA Entity for persisting document chunks and their embeddings in PostgreSQL.
 * This avoids re-calling the Gemini Embedding API on every startup.
 */
@Entity
@Table(name = "vector_documents", indexes = {
        @Index(name = "idx_vector_doc_source", columnList = "source")
})
public class VectorDocumentEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // The filename this chunk came from (e.g., "onboarding-guide.docx")
    @Column(nullable = false)
    private String source;

    // The actual text of this chunk
    @Column(columnDefinition = "TEXT", nullable = false)
    private String chunkText;

    // Embedding stored as comma-separated doubles: "0.123,0.456,0.789,..."
    // Using TEXT because PostgreSQL arrays need extra setup; this is simpler
    @Column(columnDefinition = "TEXT", nullable = false)
    private String embeddingJson;

    // MD5 or hash of chunkText — used to detect if content changed
    @Column(nullable = false)
    private String contentHash;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public VectorDocumentEntity() {}

    public VectorDocumentEntity(String source, String chunkText, String embeddingJson, String contentHash) {
        this.source = source;
        this.chunkText = chunkText;
        this.embeddingJson = embeddingJson;
        this.contentHash = contentHash;
        this.createdAt = LocalDateTime.now();
    }

    // ==================== GETTERS & SETTERS ====================

    public Long getId() { return id; }

    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public String getChunkText() { return chunkText; }
    public void setChunkText(String chunkText) { this.chunkText = chunkText; }

    public String getEmbeddingJson() { return embeddingJson; }
    public void setEmbeddingJson(String embeddingJson) { this.embeddingJson = embeddingJson; }

    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}