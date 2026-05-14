package com.marvin.onboarding_backend.repository;

import com.marvin.onboarding_backend.model.DocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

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
    Optional<DocumentChunk> findByChunkChecksum(String chunkChecksum);

    // Count chunks for a document version
    long countByDocumentIdAndVersion(String documentId, Integer version);

    // Delete chunks for a document version (used on re-ingest)
    void deleteByDocumentIdAndVersion(String documentId, Integer version);
}