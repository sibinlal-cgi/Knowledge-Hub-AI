package com.marvin.onboarding.repository;

import com.marvin.onboarding.entity.DocumentImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA Repository for managing {@link DocumentImage} persistence operations.
 */
@Repository
public interface DocumentImageRepository extends JpaRepository<DocumentImage, UUID> {

    /**
     * Retrieve all images associated with a specific page within a document version.
     * This is the primary lookup method used by the dynamic retrieval layer.
     */
    List<DocumentImage> findByDocumentIdAndVersionAndPageNumberOrderByImageIndex(
            UUID documentId, Integer version, Integer pageNumber);

    /**
     * Retrieve all images associated with a specific document version.
     */
    List<DocumentImage> findByDocumentIdAndVersionOrderByPageNumberAscImageIndexAsc(
            UUID documentId, Integer version);

    /**
     * Find an image metadata entry by its raw content checksum.
     * Facilitates byte-level image deduplication across files.
     */
    Optional<DocumentImage> findFirstByChecksum(String checksum);

    /**
     * Clean up all image metadata rows associated with a deleted document.
     */
    void deleteByDocumentId(UUID documentId);
}
