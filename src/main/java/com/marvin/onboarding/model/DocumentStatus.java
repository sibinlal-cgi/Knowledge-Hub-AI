package com.marvin.onboarding.model;

import lombok.Getter;

@Getter
public enum DocumentStatus {

    PROCESSING("PROCESSING"),
    READY("READY"),
    FAILED("FAILED");

    private final String status;

    DocumentStatus(String status) {
        this.status = status;
    }
}
