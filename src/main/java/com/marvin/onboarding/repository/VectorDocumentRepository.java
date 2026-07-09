package com.marvin.onboarding.repository;

import com.marvin.onboarding.rag.model.VectorDocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface VectorDocumentRepository
        extends JpaRepository<VectorDocumentEntity, Long> {

    // ── Backward compatible methods ───────────────────────────────────────────
    boolean existsBySource(String source);
    List<VectorDocumentEntity> findBySource(String source);
    void deleteBySource(String source);

    // ── New methods for upload-based ingestion ────────────────────────────────

    // Find embedding by chunk ID — used to reuse existing embeddings
    VectorDocumentEntity findByChunkId(Long chunkId);

    // Check if embedding already exists for a chunk
    boolean existsByChunkId(Long chunkId);

    // Delete embeddings for a document version (on re-ingest)
    void deleteByDocumentIdAndVersion(String documentId, Integer version);

    // Delete embeddings for a document
    void deleteByDocumentId(String documentId);

    /**
     * Load ALL latest-version embeddings from DB.
     * Called on startup to populate InMemoryVectorStore.
     *
     * Returns:
     * - New upload-based entries: only latest version per document
     * - Old folder-based entries (documentId IS NULL): all of them
     *   for backward compatibility
     */
    @Query("SELECT v FROM VectorDocumentEntity v WHERE " +
            "(v.documentId IS NOT NULL AND v.version = (" +
            "  SELECT MAX(v2.version) FROM VectorDocumentEntity v2 " +
            "  WHERE v2.documentId = v.documentId" +
            ")) OR v.documentId IS NULL")
    List<VectorDocumentEntity> findAllLatestVersions();
}