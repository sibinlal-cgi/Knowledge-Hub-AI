package com.marvin.onboarding.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "embeddings")
@Getter
@Setter
public class EmbeddingProperties {

    private String model;
    private Integer dimensions;
    private Integer batchSize = 50;
    private String provider;

    @Value("${gemini.api.key}")
    private String apiKey;
}
