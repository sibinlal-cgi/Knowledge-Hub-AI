package com.marvin.onboarding.config;

import dev.langchain4j.model.chat.ChatLanguageModel;
import okhttp3.OkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
@ConditionalOnProperty(name = "llm.provider", havingValue = "gemini")
public class GeminiChatConfig {

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.base.url}")
    private String baseUrl;

    @Value("${gemini.model}")
    private String model;

    @Value("${gemini.temperature}")
    private Double temparature;

    @Value("${gemini.maxTokens}")
    private Integer maxTokens;

    @Value("${gemini.timeout-seconds:60}")
    private Integer timeoutSeconds;

    @Bean
    ChatLanguageModel chatLanguageModel(OkHttpClient okHttpClient) {
        Duration timeout = Duration.ofSeconds(timeoutSeconds);
        OkHttpClient geminiClient = okHttpClient.newBuilder()
                .readTimeout(timeout)
                .callTimeout(timeout.plusSeconds(5))
                .build();

        return new GeminiRestChatModel(geminiClient, baseUrl, apiKey, model, temparature, maxTokens);
    }

}
