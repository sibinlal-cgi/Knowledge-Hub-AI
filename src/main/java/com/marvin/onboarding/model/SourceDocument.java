package com.marvin.onboarding.model;

public record SourceDocument(String documentName, String documentId, String content, Integer version, String checkSum) {
}
