package com.marvin.onboarding.model;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

/**
 * Domain structure encapsulating the extracted plain text alongside 
 * all isolated raw images discovered during file parsing.
 */
@Getter
@AllArgsConstructor
public class ParsedDocument {
    private final String plainText;
    private final List<ExtractedImage> images;
}
