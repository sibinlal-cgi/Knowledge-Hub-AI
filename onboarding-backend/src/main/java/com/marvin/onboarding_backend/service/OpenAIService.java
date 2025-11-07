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

    // maximum number of characters from context to send (simple guard)
    @Value("${onboarding.context.maxchars:3000}")
    private int maxContextChars;

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");

    public String askQuestion(String question, String context) {
        OkHttpClient client = new OkHttpClient();

        // trim context to maxContextChars, trying to keep whole passages
        String safeContext = context == null ? "" : context.trim();
        if (safeContext.length() > maxContextChars) {
            safeContext = safeContext.substring(0, maxContextChars) + "\n\n...[truncated]";
        }

        try {
            JSONObject payload = new JSONObject();
            payload.put("model", model);

            JSONArray messages = new JSONArray();

            // system message: instruct to use context and cite it if needed
            String systemMsg = "You are an assistant that answers onboarding questions using only the provided context. " +
                    "If the answer is not contained in the context, say you don't know and recommend contacting HR or the project owner. " +
                    "Context follows below:\n\n" + safeContext;
            messages.put(new JSONObject().put("role", "system").put("content", systemMsg));

            // user message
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
                    return fallbackAnswer(question, context, "Empty response body from OpenAI");
                }
                String responseBody = response.body().string();
                JSONObject json = new JSONObject(responseBody);

                if (!json.has("choices")) {
                    String errorMsg = json.optJSONObject("error") != null
                            ? json.optJSONObject("error").optString("message", "Unknown error")
                            : "No choices in response";
                    return fallbackAnswer(question, context, "OpenAI error: " + errorMsg);
                }

                return json.getJSONArray("choices")
                        .getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content").trim();
            }

        } catch (Exception e) {
            return fallbackAnswer(question, context, e.getMessage());
        }
    }

    private String fallbackAnswer(String question, String context, String reason) {
        // Basic fallback: try to answer from context with a simple contains-based check
        String ctxLower = (context == null) ? "" : context.toLowerCase();
        String qLower = (question == null) ? "" : question.toLowerCase();

        if (ctxLower.contains("vw system access") && qLower.contains("access")) {
            return "According to the onboarding docs, VW system access steps are provided in the VW Setup Instructions. " +
                    "Please check the VW Setup Instructions document for exact steps, or contact the B2B team (watch for emails from @vwgroupsupply.com).";
        }
        if (ctxLower.contains("mfa") && (qLower.contains("mfa") || qLower.contains("authenticator"))) {
            return "MFA is configured via Microsoft Authenticator as described in the onboarding documents. Follow the 'MFA Setup with Microsoft Authenticator' steps in the VW Setup Instructions.";
        }
        // general fallback
        return "I'm currently unable to access AI responses (" + reason + "). Please check the onboarding documents or contact HR/project owner.";
    }
}
