package com.marvin.onboarding.repository;

import com.marvin.onboarding.entity.DocumentChunkImage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Spring Data JPA Repository for managing explicit chunk-to-image relationships.
 */
@Repository
public interface DocumentChunkImageRepository extends JpaRepository<DocumentChunkImage, DocumentChunkImage.Id> {

    /**
     * Retrieve all mapped image UUIDs associated with a collection of retrieved chunk IDs.
     */
    @Query("SELECT dci.id.imageId FROM DocumentChunkImage dci WHERE dci.id.chunkId IN :chunkIds")
    List<UUID> findImageIdsByChunkIds(@Param("chunkIds") List<UUID> chunkIds);

    /**
     * Delete mapping records by chunk ID.
     */
    @Modifying
    @Query("DELETE FROM DocumentChunkImage dci WHERE dci.id.chunkId = :chunkId")
    void deleteByChunkId(@Param("chunkId") UUID chunkId);

    /**
     * Delete mapping records associated with a document's chunks by joining.
     */
    @Modifying
    @Query("DELETE FROM DocumentChunkImage dci WHERE dci.id.chunkId IN (SELECT dc.id FROM DocumentChunk dc WHERE dc.documentId = :documentId)")
    void deleteByDocumentId(@Param("documentId") UUID documentId);
}
