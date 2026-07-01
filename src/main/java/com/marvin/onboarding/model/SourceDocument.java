package com.marvin.onboarding.model;

import java.util.UUID;

public record SourceDocument(String documentName, UUID documentId, String content, Integer version, String checkSum) {
}
