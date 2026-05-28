package com.marvin.onboarding.repository;

import com.marvin.onboarding.entity.DocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentChunkRepository
        extends JpaRepository<DocumentChunk, UUID> {

    // Load all chunks for a document version in order
    List<DocumentChunk> findByDocumentIdAndVersionOrderByChunkIndex(
            UUID documentId, Integer version);

    // Check if a chunk with this checksum already exists
    // Used for chunk deduplication
    boolean existsByChunkChecksum(String chunkChecksum);

    // Bulk lookup by checksums
    List<DocumentChunk> findByChunkChecksumIn(Collection<String> checksums);

    // Find existing chunk by checksum
    // Used to reuse embeddings for unchanged chunks
    // Returns first match only — used for embedding reuse
    @Query("SELECT c FROM DocumentChunk c WHERE c.chunkChecksum = :checksum ORDER BY c.id DESC LIMIT 1")
    Optional<DocumentChunk> findFirstByChunkChecksum(@Param("checksum") String checksum);

    // Count chunks for a document version
    long countByDocumentIdAndVersion(UUID documentId, Integer version);

    // Delete chunks for a document version (used on re-ingest)
    void deleteByDocumentIdAndVersion(UUID documentId, Integer version);
}
