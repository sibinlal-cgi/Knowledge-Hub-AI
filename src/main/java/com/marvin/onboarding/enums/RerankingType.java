package com.marvin.onboarding.enums;

public enum RerankingType {

    NONE,
    LOCAL_HYBRID,
    GOOGLE_RANKER;

    public static RerankingType fromString(String type) {
        if (type == null) {
            return NONE;
        }
        return switch (type.toLowerCase().trim()) {
            case "local-hybrid", "local_hybrid" -> LOCAL_HYBRID;
            case "google-ranker", "google_ranker" -> GOOGLE_RANKER;
            default -> NONE;
        };
    }

}
