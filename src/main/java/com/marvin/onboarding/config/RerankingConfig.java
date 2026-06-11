package com.marvin.onboarding.config;

import com.marvin.onboarding.rag.reranking.IRerankingService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;

@Configuration
public class RerankingConfig {

    @Bean
    @Primary
    public IRerankingService activeRerankingService(
            @Qualifier("localHybridReranker") IRerankingService local,
            @Qualifier("googleRanker") IRerankingService google,
            @Value("${marvin.reranking.type:local-hybrid}") String type) {
        
        if ("google-ranker".equalsIgnoreCase(type.trim())) {
            return google;
        }
        return local;
    }
}
