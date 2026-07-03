package com.marvin.onboarding.model;

import java.io.InputStream;
import java.util.Map;

/**
 * Unified, source-agnostic representation of a document payload to ingest.
 */
public record IngestionRequest(
    String documentName,
    InputStream contentStream,
    long size,
    String externalSource,
    Map<String, String> metadata
) {}
