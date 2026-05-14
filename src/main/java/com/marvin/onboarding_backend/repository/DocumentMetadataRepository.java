package com.marvin.onboarding_backend.repository;

import com.marvin.onboarding_backend.model.DocumentMetadata;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface DocumentMetadataRepository
        extends JpaRepository<DocumentMetadata, Long> {

    // Find document by its UUID
    Optional<DocumentMetadata> findByDocumentId(String documentId);

    // Check if a file with this exact checksum already exists
    // Used for duplicate upload detection
    boolean existsByChecksum(String checksum);

    // Find document by checksum — to return info about existing duplicate
    Optional<DocumentMetadata> findByChecksum(String checksum);

    // Find latest version of a document by filename
    // Used when re-uploading to get current version number
    @Query("SELECT d FROM DocumentMetadata d WHERE d.documentName = :documentName " +
            "ORDER BY d.version DESC LIMIT 1")
    Optional<DocumentMetadata> findLatestByDocumentName(
            @Param("documentName") String documentName);
}