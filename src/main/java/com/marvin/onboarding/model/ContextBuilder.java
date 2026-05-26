package com.marvin.onboarding.model;

import com.marvin.onboarding.constants.Constants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Component
@Slf4j
public class ContextBuilder {

    public ContextResponse buildContext(ContextRequest request) {

        validate(request);

        StringBuilder contextBuilder = new StringBuilder();
        int totalLength = 0;
        int index = 1;

        for (RetrievedChunk chunk : request.getChunks()) {
            String content = chunk.getContent();
            // This will ignore results when the score is greater than .5
            //if(chunk.getScore() < 0.5) continue; // TODO: check this later by evaluating results
            String formattedChunk = formatChunk(index++, content);
            if (totalLength + formattedChunk.length() > Constants.MAX_CONTEXT_CHARS) {
                break; // to avoid token exploitation
            }
            contextBuilder.append(formattedChunk);
            totalLength = totalLength + formattedChunk.length();
        }

        String finalPrompt = buildPrompt(request.getQuery(), contextBuilder.toString());
        log.info("Context built with {} characters", totalLength);

        return ContextResponse.builder()
                .prompt(finalPrompt)
                .build();
    }

    private String buildPrompt(String query, String context) {

        return """
                You are an AI assistant helping users with onboarding instructions.
                
                Rules:
                    - Answer ONLY from the provided context
                    - If partial information is available, provide the best possible answer
                    - If no relevant info exists, say:
                         "I could not find relevant information in the provided documents."
                    - Be concise and clear
                
                ---------------------
                CONTEXT:
                %s
                ---------------------
                
                QUESTION:
                %s
                
                ANSWER:
                """.formatted(context, query);
    }

    private String formatChunk(int index, String content) {
        return "\n[" + index + "] " + content + "\n";
    }

    private void validate(ContextRequest request) {
        if (request.getQuery() == null || request.getQuery().isBlank()) {
            throw new IllegalArgumentException("Query cannot be empty");
        }

        if (request.getChunks() == null || request.getChunks().isEmpty()) {
            throw new IllegalArgumentException("No chunks available for context");
        }
    }
}
