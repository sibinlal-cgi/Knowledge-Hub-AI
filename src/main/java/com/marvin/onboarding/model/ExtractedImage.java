package com.marvin.onboarding.model;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.UUID;

/**
 * Domain model representing an extracted image from a parsed document, 
 * capturing its bytes, formatting, sequence location, and nearest paragraph text.
 */
@Getter
@AllArgsConstructor
public class ExtractedImage {
    private final UUID id;
    private final byte[] bytes;
    private final String mimeType;
    private final int pageNumber;
    private final int imageIndex;
    /**
     * The paragraph text immediately surrounding or adjacent to the image.
     * This provides a completely clean context string used to map the image to its parent chunk 
     * without needing character offset math or embedded tokens.
     */
    private final String surroundingParagraphText;
}
