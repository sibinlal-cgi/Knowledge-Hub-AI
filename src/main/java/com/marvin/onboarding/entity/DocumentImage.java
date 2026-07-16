package com.marvin.onboarding.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Stores metadata for every extracted image from uploaded onboarding documents.
 * 
 * This metadata provides a clean, relational linkage between retrieved text chunks
 * (which map to parent documents, versions, and pages) and the physical visual assets,
 * keeping the text chunks free of implementation-specific tags or embedded tokens.
 *
 * Table: document_images
 */
@Entity
@Table(name = "document_images", indexes = {
        @Index(name = "idx_doc_img_doc_page", columnList = "document_id, version, page_number"),
        @Index(name = "idx_doc_img_document_version", columnList = "document_id, version"),
        @Index(name = "idx_doc_img_checksum", columnList = "checksum")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentImage {

    @Id
    @Column(nullable = false, length = 36)
    private UUID id;

    /**
     * UUID linking back to the DocumentMetadata.
     */
    @Column(name = "document_id", nullable = false, length = 36)
    private UUID documentId;

    @Column(name = "document_name", nullable = false)
    private String documentName;

    /**
     * Version of the document this image belongs to.
     */
    @Column(nullable = false)
    private Integer version;

    /**
     * The exact page number where the image sits.
     * Use -1 for flowable/unpaged formats like DOCX.
     */
    @Column(name = "page_number", nullable = false)
    private Integer pageNumber;

    /**
     * Order of the image sequence within the specific page or document.
     */
    @Column(name = "image_index", nullable = false)
    private Integer imageIndex;

    /**
     * Abstract storage descriptor/URI (e.g. "local://{id}.png", "s3://...")
     */
    @Column(name = "storage_path", nullable = false, length = 512)
    private String storagePath;

    @Column(name = "mime_type", nullable = false, length = 100)
    private String mimeType;

    @Column
    private Integer width;

    @Column
    private Integer height;

    /**
     * SHA-256 of raw image bytes to facilitate content deduplication.
     */
    @Column(nullable = false, length = 64)
    private String checksum;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
