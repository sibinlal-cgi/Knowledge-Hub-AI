package com.marvin.onboarding.service.llm;

import dev.langchain4j.model.chat.ChatLanguageModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class DefaultLlmService implements ILlmService {

    private final ChatLanguageModel chatLanguageModel;

    @Override
    public LlmResponse generate(LlmRequest request) {

        validate(request);
        try {
            String prompt = request.getPrompt();

            log.info("Sending request to LLM...");

            String response = chatLanguageModel.generate(prompt);

            if (response == null || response.isBlank()) {
                throw new RuntimeException("Empty response from LLM");
            }

            log.info("-------LLM response generated successfully---------");
            log.info(response);
            log.info("---------------------------");

            return LlmResponse.builder()
                    .answer(response.trim())
                    .build();
        } catch (Exception ex) {
            log.error("Error while calling LLM" + ex.getMessage());
            throw new RuntimeException("LLM generation failed", ex.getCause());
        }
    }

    private void validate(LlmRequest request) {
        if (request == null || request.getPrompt() == null || request.getPrompt().isBlank()) {
            throw new IllegalArgumentException("Prompt cannot be empty");
        }
    }
}
