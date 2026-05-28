package com.marvin.onboarding.model;

import com.marvin.onboarding.constants.Constants;
import com.marvin.onboarding.entity.ChatMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;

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
            String sourceName = chunk.getDocumentName();
            
            // This will ignore results when the score is greater than .5
            if(chunk.getScore() < 0.5) continue; // TODO: check this later by evaluating results
            
            String formattedChunk = formatChunk(index++, content, sourceName);
            if (totalLength + formattedChunk.length() > Constants.MAX_CONTEXT_CHARS) {
                break; // to avoid token exploitation
            }
            contextBuilder.append(formattedChunk);
            totalLength = totalLength + formattedChunk.length();
        }

        String historyContext = buildHistory(request.getHistory());
        String finalPrompt = buildPrompt(request.getQuery(), contextBuilder.toString(), historyContext);
        log.info("Context built with {} characters", totalLength);
        log.info("---Final prompt:---/n" + finalPrompt);
        log.info("-------------------------------------");

        return ContextResponse.builder()
                .prompt(finalPrompt)
                .build();
    }

    private String buildHistory(List<ChatMessage> history) {
        if (history == null || history.isEmpty()) return "No prior conversation.";
        StringBuilder sb = new StringBuilder();
        for (ChatMessage msg : history) {
            sb.append(msg.getRole().toUpperCase()).append(": ").append(msg.getMessage()).append("\n");
        }
        return sb.toString();
    }

    private String buildPrompt(String query, String context, String history) {

        return """
                You are an AI assistant helping users with onboarding instructions.
                
                Rules:
                    - Answer ONLY from the provided context
                    - At the end of your answer, clearly state the source in the format: [source: filename]. If
                       multiple sources are used, list them all.
                    - Use the CONVERSATION HISTORY to understand follow-up questions
                    - If partial information is available, provide the best possible answer
                    - If the CONTEXT does not contain the answer, you may use your general knowledge to help the user
                    - If you use your general knowledge, add a disclaimer: "(Note: This information is not from the official onboarding
                         documents.)"
                    - Be concise and clear
                
                ---------------------
                CONVERSATION HISTORY:
                %s
                ---------------------
                CONTEXT:
                %s
                ---------------------
                
                QUESTION:
                %s
                
                ANSWER:
                """.formatted(history, context, query);
    }
// - If no relevant info exists, say:
//                         "I could not find relevant information in the provided documents."


    private String formatChunk(int index, String content, String sourceName) {
        return "\n--- Chunk " + index + " [Source: " + sourceName + "] ---\n" + content + "\n";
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
