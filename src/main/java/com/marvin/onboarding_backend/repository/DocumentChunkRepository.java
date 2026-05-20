package com.marvin.onboarding_backend.repository;

import com.marvin.onboarding_backend.model.DocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentChunkRepository
        extends JpaRepository<DocumentChunk, Long> {

    // Load all chunks for a document version in order
    List<DocumentChunk> findByDocumentIdAndVersionOrderByChunkIndex(
            String documentId, Integer version);

    // Check if a chunk with this checksum already exists
    // Used for chunk deduplication
    boolean existsByChunkChecksum(String chunkChecksum);

    // Find existing chunk by checksum
    // Used to reuse embeddings for unchanged chunks
    // Returns first match only — used for embedding reuse
    @Query("SELECT c FROM DocumentChunk c WHERE c.chunkChecksum = :checksum ORDER BY c.id DESC LIMIT 1")
    Optional<DocumentChunk> findFirstByChunkChecksum(@Param("checksum") String checksum);

    // Count chunks for a document version
    long countByDocumentIdAndVersion(String documentId, Integer version);

    // Delete chunks for a document version (used on re-ingest)
    void deleteByDocumentIdAndVersion(String documentId, Integer version);
}