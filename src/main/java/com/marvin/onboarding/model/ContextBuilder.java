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
            
            // This will ignore results when the score is less than 0.5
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
                1. Answer using the provided CONTEXT. 
                2. If the CONTEXT contains relevant information to answer the question:
                   - Provide a concise and clear answer based ONLY on the context.
                   - At the very end of your answer, list the sources in this exact format: [source: filename1, filename2].
                3. If the CONTEXT does NOT contain relevant information:
                   - You may use your general knowledge to assist the user.
                   - If you use general knowledge, you MUST include this disclaimer: "(Note: This information is not from the official onboarding documents.)"
                   - In this case, you MUST NOT cite any filenames from the context. Instead, at the very end of your response, write exactly: [source: none]
                4. If no information is available at all (neither in context nor in general knowledge):
                   - State that you cannot answer.
                   - At the very end of your response, write exactly: [source: none]
                5. Use the CONVERSATION HISTORY to understand follow-up questions.
                6. Do NOT invent, guess, or infer source filenames. Only use names exactly as shown in the context (e.g., [Source: filename.docx]).
                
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
