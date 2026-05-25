package com.marvin.onboarding.rag.chunking;

import com.marvin.onboarding.enums.ChunkingType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ChunkingStrategyFactory {

    private final RecursiveDocumentChunkingStrategy recursiveDocumentChunkingStrategy;
    private final ManualDocumentChunkingStrategy manualDocumentChunkingStrategy;
    private final OnboardingChunkingStrategy onboardingChunkingStrategy;

    public IChunkingStrategy getChunkingStrategy(ChunkingType chunkingType) {
        return switch (chunkingType) {
            case RECURSIVE -> recursiveDocumentChunkingStrategy;
            case MANUAL -> manualDocumentChunkingStrategy;
            case ONBOARDING -> onboardingChunkingStrategy;
        };
    }

}
