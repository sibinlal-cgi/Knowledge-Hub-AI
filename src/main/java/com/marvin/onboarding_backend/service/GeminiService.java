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

    @Value("${onboarding.context.maxchars:3000}")
    private int maxContextChars;

    private static final MediaType JSON =
            MediaType.get("application/json; charset=utf-8");

    private final OkHttpClient client = new OkHttpClient.Builder()
            .retryOnConnectionFailure(true)
            .build();

    // =========================
    // SYSTEM INSTRUCTION (Same as Playground)
    // =========================

    private static final String SYSTEM_INSTRUCTION =
            "You are a project onboarding assistant for developers.\n\n"
                    + "You help new developers understand:\n"
                    + "- project setup\n"
                    + "- GitHub access and whitelisting\n"
                    + "- documentation\n"
                    + "- environment setup\n"
                    + "- internal tools\n"
                    + "- installation steps\n\n"
                    + "Rules:\n"
                    + "1. If the user greets you (hello, hi, hey), respond normally and welcome them.\n"
                    + "2. If the question relates to project documentation, use the provided context.\n"
                    + "3. If the documentation does not contain the answer, say:\n"
                    + "\"The documentation does not contain this information.\"\n"
                    + "4. Never invent company information that is not in the documentation.\n"
                    + "5. Format answers clearly using headings, bullet points, or numbered steps.\n"
                    + "6. Avoid long paragraphs. Keep answers readable.\n\n"
                    + "Example format:\n\n"
                    + "### GitHub Whitelisting\n\n"
                    + "To whitelist GitHub:\n"
                    + "1. Open the MyIT portal\n"
                    + "2. Raise a new request\n"
                    + "3. Select GitHub URL access\n"
                    + "4. Provide business justification\n"
                    + "5. Wait for IT approval\n";

    // =========================
    // RAG + FOLLOW-UP MEMORY
    // =========================

    public String askQuestionWithHistory(String question,
                                         String context,
                                         String history) {

        String combinedQuestion = question;

        if (history != null && !history.isBlank()) {
            combinedQuestion += "\n\nPrevious conversation:\n" + history;
        }

        return askQuestion(combinedQuestion, context);
    }

    // =========================
    // CONTEXT MODE (RAG)
    // =========================

    public String askQuestion(String question, String context) {

        String safeContext = context == null ? "" : context.trim();

        if (safeContext.length() > maxContextChars) {
            safeContext = safeContext.substring(0, maxContextChars)
                    + "\n...[truncated]";
        }

        String prompt =
                "Use the following project documentation to answer the user.\n\n"
                        + "----------------------\n"
                        + "DOCUMENTATION CONTEXT\n"
                        + "----------------------\n"
                        + safeContext + "\n\n"
                        + "----------------------\n"
                        + "USER QUESTION\n"
                        + "----------------------\n"
                        + question;

        for (int i = 0; i < 3; i++) {

            try {
                return callGeminiAPI(prompt);
            }
            catch (Exception e) {

                System.out.println("Retrying Gemini API... attempt " + (i + 1));

                try {
                    Thread.sleep(1200);
                } catch (InterruptedException ignored) {}

            }
        }

        return fallbackAnswer("Gemini API failed after retries");
    }

    // =========================
    // GENERAL CHAT
    // =========================

    public String chatGeneral(String question) {
        try {
            return callGeminiAPI(question);
        } catch (Exception e) {
            return fallbackAnswer(e.getMessage());
        }
    }

    // =========================
    // CORE GEMINI API CALL
    // =========================

    private String callGeminiAPI(String userPrompt) throws IOException {

        JSONObject payload = new JSONObject();

        // System instruction
        JSONArray systemParts = new JSONArray();
        systemParts.put(new JSONObject().put("text", SYSTEM_INSTRUCTION));

        JSONObject systemInstruction = new JSONObject();
        systemInstruction.put("parts", systemParts);

        payload.put("system_instruction", systemInstruction);

        // User prompt
        JSONArray userParts = new JSONArray();
        userParts.put(new JSONObject().put("text", userPrompt));

        JSONArray contents = new JSONArray();

        contents.put(new JSONObject()
                .put("role", "user")
                .put("parts", userParts));

        payload.put("contents", contents);

        // Generation settings (same as Playground)
        JSONObject generationConfig = new JSONObject();
        generationConfig.put("temperature", 0.3);
        generationConfig.put("topP", 0.9);

        payload.put("generationConfig", generationConfig);

        String url = baseUrl + "/models/" + model + ":generateContent?key=" + apiKey;

        Request request = new Request.Builder()
                .url(url)
                .addHeader("Content-Type", "application/json")
                .post(RequestBody.create(payload.toString(), JSON))
                .build();

        try (Response response = client.newCall(request).execute()) {

            if (response.body() == null) {
                return fallbackAnswer("Empty response body");
            }

            String body = response.body().string();

            System.out.println("Gemini Raw Response: " + body);

            JSONObject json = new JSONObject(body);

            if (json.has("error")) {
                JSONObject error = json.getJSONObject("error");
                String message = error.optString("message", "Unknown API error");
                return "Gemini API Error: " + message;
            }

            if (json.has("candidates")) {

                JSONArray candidates = json.getJSONArray("candidates");

                if (candidates.length() > 0) {

                    JSONObject content =
                            candidates.getJSONObject(0)
                                    .getJSONObject("content");

                    JSONArray parts =
                            content.getJSONArray("parts");

                    if (parts.length() > 0) {

                        return parts
                                .getJSONObject(0)
                                .getString("text")
                                .trim();
                    }
                }
            }

            return "Unexpected response structure from Gemini API.";

        }
    }

    // =========================
    // FALLBACK RESPONSE
    // =========================

    private String fallbackAnswer(String reason) {
        return "I'm unable to retrieve AI responses (" + reason + "). "
                + "Please check API key, network, or Gemini API settings.";
    }
}