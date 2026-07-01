package com.marvin.onboarding.config;

import dev.langchain4j.model.embedding.EmbeddingModel;
import dev.langchain4j.model.googleai.GoogleAiEmbeddingModel;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConditionalOnProperty(name = "embeddings.provider", havingValue = "gemini")
@RequiredArgsConstructor
public class GeminiEmbeddingConfig {

    private final EmbeddingProperties embeddingProperties;

    @Bean
    public EmbeddingModel embeddingModel() {
        var builder = GoogleAiEmbeddingModel.builder()
                .apiKey(embeddingProperties.getApiKey())
                .modelName(embeddingProperties.getModel());

        if (embeddingProperties.getDimensions() != null) {
            builder.outputDimensionality(embeddingProperties.getDimensions());
        }

        return builder.build();
    }
}