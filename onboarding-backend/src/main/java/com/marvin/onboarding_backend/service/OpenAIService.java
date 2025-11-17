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
            String systemMsg =
                    "You are an assistant that answers strictly using the provided onboarding document context.\n" +
                            "If the answer is NOT in the context, clearly say you don't know.\n\n" +
                            "When answering:\n" +
                            "• Start with a short 1–2 line summary\n" +
                            "• Provide key points in bullet form\n" +
                            "• Add section headers if needed\n" +
                            "• End with a short actionable summary\n\n" +
                            "Context:\n" + safeContext;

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
