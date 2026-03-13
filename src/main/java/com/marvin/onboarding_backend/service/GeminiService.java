package com.marvin.onboarding_backend.service;

import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;

@Service
public class GeminiService {

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.base.url}")
    private String baseUrl;

    @Value("${gemini.model:gemini-2.5-flash}")
    private String model;

    @Value("${onboarding.context.maxchars:4000}")
    private int maxContextChars;

    private static final MediaType JSON =
            MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient client = new OkHttpClient();

    private static final String SYSTEM_INSTRUCTION =
            """
You are a developer onboarding assistant.

Your role is to help new developers understand project setup,
internal tools, environment configuration and documentation.

Rules:

1. Use ONLY the provided documentation context.
2. Do NOT invent information.
3. If the answer is not present say exactly:
"This information is not available in the onboarding documentation."
4. Prefer bullet points and structured answers.
""";

    public String askQuestion(String question,
                              String context,
                              String history) {

        String safeContext = context == null ? "" : context;

        if (safeContext.length() > maxContextChars) {

            safeContext = safeContext.substring(0, maxContextChars)
                    + "\n...[truncated]";
        }

        String prompt =
                """
DOCUMENTATION CONTEXT
---------------------
%s

CHAT HISTORY
---------------------
%s

USER QUESTION
---------------------
%s

Answer using ONLY the documentation.
""".formatted(safeContext, history, question);

        try {
            return callGeminiAPI(prompt);
        }
        catch (Exception e) {
            return fallbackAnswer(e.getMessage());
        }
    }

    public String chatGeneral(String question) {

        try {
            return callGeminiAPI(question);
        }
        catch (Exception e) {
            return fallbackAnswer(e.getMessage());
        }
    }

    private String callGeminiAPI(String userPrompt) throws IOException {

        JSONObject payload = new JSONObject();

        JSONArray systemParts = new JSONArray();
        systemParts.put(new JSONObject().put("text", SYSTEM_INSTRUCTION));

        JSONObject systemInstruction = new JSONObject();
        systemInstruction.put("parts", systemParts);

        payload.put("system_instruction", systemInstruction);

        JSONArray userParts = new JSONArray();
        userParts.put(new JSONObject().put("text", userPrompt));

        JSONArray contents = new JSONArray();
        contents.put(new JSONObject()
                .put("role", "user")
                .put("parts", userParts));

        payload.put("contents", contents);

        JSONObject generationConfig = new JSONObject();
        generationConfig.put("temperature", 0.2);
        generationConfig.put("maxOutputTokens", 512);

        payload.put("generationConfig", generationConfig);

        String url =
                baseUrl + "/models/" + model + ":generateContent?key=" + apiKey;

        Request request = new Request.Builder()
                .url(url)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(payload.toString(), JSON))
                .build();

        try (Response response = client.newCall(request).execute()) {

            if (response.body() == null) {
                return fallbackAnswer("Empty Gemini response");
            }

            String body = response.body().string();

            JSONObject json = new JSONObject(body);

            if (!json.has("candidates")) {
                return fallbackAnswer("Invalid Gemini response");
            }

            JSONArray candidates = json.getJSONArray("candidates");

            JSONObject content =
                    candidates.getJSONObject(0)
                            .getJSONObject("content");

            JSONArray parts =
                    content.getJSONArray("parts");

            return parts
                    .getJSONObject(0)
                    .getString("text")
                    .trim();
        }
    }

    private String fallbackAnswer(String reason) {

        return "⚠️ AI service unavailable (" + reason + "). Please try again later.";
    }
}