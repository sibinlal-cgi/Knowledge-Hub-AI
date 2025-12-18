package com.marvin.onboarding_backend.service;

import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class OpenAIService {

    @Value("${openai.api.key}")
    private String apiKey;

    @Value("${openai.model:gpt-3.5-turbo}")
    private String model;

    @Value("${onboarding.context.maxchars:3000}")
    private int maxContextChars;

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");


    // =========================
    //   RAG + FOLLOW-UP MEMORY
    // =========================
    public String askQuestionWithHistory(String question, String context, String history) {
        String combined = question;

        if (history != null && !history.isBlank()) {
            combined += "\n\nPrevious conversation:\n" + history;
        }

        return askQuestion(combined, context);
    }


    // =========================
    //       CONTEXT MODE
    // =========================
    public String askQuestion(String question, String context) {

        OkHttpClient client = new OkHttpClient();

        String safeContext = context == null ? "" : context.trim();

        if (safeContext.length() > maxContextChars) {
            safeContext = safeContext.substring(0, maxContextChars) + "\n\n...[truncated]";
        }

        try {
            JSONObject payload = new JSONObject();
            payload.put("model", model);

            JSONArray messages = new JSONArray();

            // Improved structured system prompt

            /*String systemMsg =
                    "You are a friendly, conversational assistant. " +
                            "Respond only in plain text. Do NOT use markdown formatting such as *, -, **, or #. " +
                            "When listing items, ALWAYS put each point on a new line using this exact format:" +
                            "\n1) First point" +
                            "\n2) Second point" +
                            "\n3) Third point" +
                            "\nThis spacing and alignment must always be followed. " +
                            "Keep responses simple and short, and feel free to ask follow-up questions. " +
                            "Use the provided onboarding context only when relevant." +
                            "\n\nContext:\n" + safeContext;*/
            String systemMsg =
                    "You are a friendly, conversational assistant. " +
                            "Respond ONLY in clean plain text (no markdown, no asterisks formatting, no hashtags). " +
                            "When giving answers, ALWAYS format them using bullet points EXACTLY like this:" +
                            "\n• First point" +
                            "\n• Second point" +
                            "\n• Third point" +
                            "\n\nRules you must follow strictly:" +
                            "\n• Each bullet must be on a NEW LINE." +
                            "\n• Do NOT use numbered lists (1, 2, 3)." +
                            "\n• Do NOT merge multiple ideas into one bullet." +
                            "\n• Keep answers crisp, simple, and readable." +
                            "\n• If the user asks a complex question, split the answer into multiple bullets." +
                            "\n• NEVER output raw markdown symbols like *, #, or **." +
                            "\n\nUse the following onboarding context ONLY when the question is related to the company or onboarding process:" +
                            "\n\nContext:\n" + safeContext;




            messages.put(new JSONObject().put("role", "system").put("content", systemMsg));
            messages.put(new JSONObject().put("role", "user").put("content", question));

            payload.put("messages", messages);

            Request request = new Request.Builder()
                    .url("https://api.openai.com/v1/chat/completions")
                    .addHeader("Authorization", "Bearer " + apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(RequestBody.create(payload.toString(), JSON))
                    .build();

            try (Response response = client.newCall(request).execute()) {

                if (response.body() == null) {
                    return fallbackAnswer(question, context, "Empty response body");
                }

                String responseBody = response.body().string();
                JSONObject json = new JSONObject(responseBody);

                if (!json.has("choices")) {
                    String err = json.optJSONObject("error") != null
                            ? json.getJSONObject("error").optString("message", "Unknown error")
                            : "No choices in response";
                    return fallbackAnswer(question, context, err);
                }

                return json.getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content")
                        .trim();
            }

        } catch (Exception e) {
            return fallbackAnswer(question, context, e.getMessage());
        }
    }


    // =========================
    //      GENERAL CHAT MODE
    // =========================
    public String chatGeneral(String question) {

        try {
            OkHttpClient client = new OkHttpClient();

            JSONObject payload = new JSONObject();
            payload.put("model", model);

            JSONArray messages = new JSONArray();
            messages.put(new JSONObject()
                    .put("role", "system")
                    .put("content", "You are a helpful assistant. Respond normally without using document context."));
            messages.put(new JSONObject()
                    .put("role", "user")
                    .put("content", question));

            Request request = new Request.Builder()
                    .url("https://api.openai.com/v1/chat/completions")
                    .addHeader("Authorization", "Bearer " + apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(RequestBody.create(payload.toString(), JSON))
                    .build();

            try (Response response = client.newCall(request).execute()) {
                return new JSONObject(response.body().string())
                        .getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content")
                        .trim();
            }

        } catch (Exception e) {
            return "Sorry, I couldn't process your question right now.";
        }
    }


    // =========================
    //          FALLBACK
    // =========================
    private String fallbackAnswer(String question, String context, String reason) {
        return "I'm unable to retrieve AI responses (" + reason + "). " +
                "Please check the onboarding documents or contact HR/project owner.";
    }
}
