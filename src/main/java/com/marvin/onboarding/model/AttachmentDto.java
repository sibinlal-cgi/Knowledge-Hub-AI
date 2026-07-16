package com.marvin.onboarding.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Clean, generic DTO holding details of any resource linked dynamically to retrieved text chunks.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttachmentDto {
    private UUID id;
    private String type; // e.g., "IMAGE", "PDF", "VIDEO"
    private String title;
    private String url;
    private String mimeType;
    private String sourceDocument;
    private Integer pageNumber;
}
