package com.marvin.onboarding.repository;

import com.marvin.onboarding.entity.DocumentChunk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DocumentChunkRepository
        extends JpaRepository<DocumentChunk, UUID> {

    // Load all chunks for a document version in order
    List<DocumentChunk> findByDocumentIdAndVersionOrderByChunkIndex(
            UUID documentId,
            Integer version
    );

    // Bulk lookup by checksums
    List<DocumentChunk> findByChunkChecksumIn(
            Collection<String> checksums
    );

    // Get existing checksums globally across all documents
    @Query("""
           SELECT c.chunkChecksum
           FROM DocumentChunk c
           WHERE c.chunkChecksum IN :checksums
           """)
    Set<String> findExistingChecksums(
            @Param("checksums") Set<String> checksums
    );

    // Find existing chunk by checksum
    @Query("""
           SELECT c
           FROM DocumentChunk c
           WHERE c.chunkChecksum = :checksum
           ORDER BY c.id DESC
           LIMIT 1
           """)
    Optional<DocumentChunk> findFirstByChunkChecksum(
            @Param("checksum") String checksum
    );

    // Count chunks for a document version
    long countByDocumentIdAndVersion(
            UUID documentId,
            Integer version
    );

    // Delete chunks for a document version
    void deleteByDocumentIdAndVersion(
            UUID documentId,
            Integer version
    );
}