package com.marvin.onboarding.rag.reranking;

import com.marvin.onboarding.enums.RerankingType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RerankingStrategyFactory {

    private final NoOpRerankingService noOpRerankingService;
    private final LocalHybridRerankingService localHybridRerankingService;
    private final GoogleRankerRerankingService googleRankerRerankingService;

    public IRerankingService getRerankingStrategy(RerankingType rerankingType) {
        return switch (rerankingType) {
            case NONE -> noOpRerankingService;
            case LOCAL_HYBRID -> localHybridRerankingService;
            case GOOGLE_RANKER -> googleRankerRerankingService;
        };
    }
}
