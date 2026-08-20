package com.marvin.onboarding.model;

import com.marvin.onboarding.constants.Constants;
import com.marvin.onboarding.entity.ChatMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Enterprise service acting as the single source of truth for context gathering and prompt building.
 * Automatically filters chunk records by score threshold, overlap configurations, and context window limits,
 * returning both the prompt string and the list of chunks that actually contributed to the context.
 */
@Component
@Slf4j
public class ContextBuilder {

    public ContextResponse buildContext(ContextRequest request) {

        validate(request);

        StringBuilder contextBuilder = new StringBuilder();
        List<RetrievedChunk> acceptedChunks = new ArrayList<>();
        int totalLength = 0;
        int index = 1;

        for (RetrievedChunk chunk : request.getChunks()) {
            String content = chunk.getContent();
            String sourceName = chunk.getDocumentName();
            
            // Single source of truth: filter results where score is less than 0.50
            if (chunk.getScore() < 0.50) continue;
            
            // Strip any [IMG_LOC_ID:uuid] markers from the text content before sending to LLM
            String cleanContent = content != null ? content.replaceAll("\\[IMG_LOC_ID:[a-fA-F0-9\\-]{36}\\]", "").trim() : "";
            
            String formattedChunk = formatChunk(index++, cleanContent, sourceName);
            if (totalLength + formattedChunk.length() > Constants.MAX_CONTEXT_CHARS) {
                break; // stop to avoid token exploitation
            }
            contextBuilder.append(formattedChunk);
            acceptedChunks.add(chunk);
            totalLength = totalLength + formattedChunk.length();
        }

        String historyContext = buildHistory(request.getHistory());
        String finalPrompt = buildPrompt(request.getQuery(), contextBuilder.toString(), historyContext);
        log.info("Context built with {} characters. Selected {} chunks.", totalLength, acceptedChunks.size());
        log.info("Final prompt size: {} chars", finalPrompt.length());
        log.info("-------------------------------------");

        return ContextResponse.builder()
                .prompt(finalPrompt)
                .acceptedChunks(acceptedChunks)
                .build();
    }

    private String buildHistory(List<ChatMessage> history) {

        if (history == null || history.isEmpty()) {
            return "No prior conversation.";
        }

        StringBuilder sb = new StringBuilder();

        int currentSize = 0;

        // Start from latest messages
        for (int i = history.size() - 1; i >= 0; i--) {

            ChatMessage msg = history.get(i);

            String formattedMessage =
                    msg.getRole().toUpperCase() + ": "
                            + msg.getMessage() + "\n";

            // Stop if history becomes too large
            if (currentSize + formattedMessage.length()
                    > Constants.MAX_HISTORY_CHARS) {
                break;
            }
            // Insert at beginning to maintain order
            sb.insert(0, formattedMessage);

            currentSize += formattedMessage.length();
        }

        return sb.toString();
    }

    private String buildPrompt(String query, String context, String history) {

        return """
    You are an AI onboarding assistant helping users with onboarding-related questions.

    Rules:

    1. Use the provided CONTEXT as the primary source of information.

    2. If the CONTEXT contains relevant or partially relevant information:
       - Answer clearly and naturally using the available context.
       - You may combine information from multiple chunks.
       - Do NOT say "I cannot answer" if useful information exists.

    3. If the CONTEXT does not contain enough information:
       - You may use general knowledge to help the user.
       - In that case, include this note exactly:
         (Note: This information is not from the official onboarding documents.)

    4. If absolutely no relevant information is available:
       - Say that you cannot answer the question.
       - At the end write exactly:
         [source: none]

    5. Always respond in the same language as the latest QUESTION.
       - English question → English answer
       - German question → German answer

    6. Only cite source filenames actually used in the answer.
       - Format:
         [source: filename1.docx, filename2.docx]

    7. If no document sources were used, write exactly:
       [source: none]

    8. Use CONVERSATION HISTORY for follow-up questions and context understanding.

    9. When the CONTEXT contains a URL associated with a resource, preserve the exact URL when mentioning that resource. Format the resource name as a Markdown link using that exact URL. Never invent, modify, shorten, or replace URLs. Do not create a link when no URL is provided in the CONTEXT.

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
