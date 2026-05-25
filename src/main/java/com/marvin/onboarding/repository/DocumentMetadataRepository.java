package com.marvin.onboarding.repository;

import com.marvin.onboarding.entity.DocumentMetadata;
import com.marvin.onboarding.model.DocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface DocumentMetadataRepository
        extends JpaRepository<DocumentMetadata, UUID> {

    // Find document by its UUID
    Optional<DocumentMetadata> findByDocumentId(UUID documentId);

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

    @Modifying
    @Query("UPDATE DocumentMetadata d SET d.status = :status WHERE d.documentId = :documentId")
    void updateStatus(UUID documentId, DocumentStatus status);
}