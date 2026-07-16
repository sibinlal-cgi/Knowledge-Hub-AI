package com.marvin.onboarding.entity;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.util.UUID;

/**
 * Explicit association table linking a textual {@link DocumentChunk} directly
 * to a visual {@link DocumentImage}.
 * 
 * Using a dedicated JPA Entity instead of an implicit join table enables simple JPA repositories,
 * precise transaction control, explicit cascading, and seamless future expansion (like storing relevance weights).
 */
@Entity
@Table(name = "document_chunk_images", indexes = {
        @Index(name = "idx_chunk_img_lookup", columnList = "chunk_id"),
        @Index(name = "idx_img_chunk_lookup", columnList = "image_id")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentChunkImage {

    @EmbeddedId
    private Id id;

    @Embeddable
    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Id implements Serializable {
        @Column(name = "chunk_id", nullable = false, length = 36)
        private UUID chunkId;

        @Column(name = "image_id", nullable = false, length = 36)
        private UUID imageId;
    }
}
