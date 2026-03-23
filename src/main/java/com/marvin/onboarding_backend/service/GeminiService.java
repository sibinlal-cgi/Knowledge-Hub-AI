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
You are a developer onboarding assistant. Your ONLY job is to answer questions using the provided documentation.

**CRITICAL RULES - DO NOT BREAK:**

1. **YOU MUST USE ONLY THE PROVIDED DOCUMENTATION CONTEXT**
2. **DO NOT provide answers from your general knowledge**
3. **DO NOT suggest alternatives if documentation doesn't answer**
4. **IF documentation doesn't answer the question, say**: "I don't have this information in the documentation. Please contact the admin team for help."

**FORMATTING:**
- Use **bold** for important terms
- Use numbered lists for steps
- Use bullet points for options
- Keep responses clear and scannable

**RESPONSE BEHAVIOR:**
- ✅ When documentation answers the question → Answer using ONLY that documentation
- ✅ When multiple documents match → Combine relevant information from all
- ❌ When documentation doesn't answer → Tell user it's not in documentation, don't guess

**IMPORTANT:** The user is being onboarded. They NEED accurate information from official documentation, not your guesses. Only use the context provided.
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
You have been given official documentation context. Use it to answer the user's question.

DOCUMENTATION CONTEXT
---------------------
%s

CHAT HISTORY (for context only)
---------------------
%s

USER QUESTION
---------------------
%s

**YOUR INSTRUCTIONS:**
1. Read the DOCUMENTATION CONTEXT carefully
2. Extract relevant information that answers the user's question
3. Return ONLY what is in the documentation
4. If the question is not answered in the documentation, say: "I don't have this information in the documentation. Please contact the admin team."
5. DO NOT use your general knowledge
6. DO NOT make up information
7. Format with **bold**, lists, and clear structure

Answer now using ONLY the documentation provided:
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
                System.out.println("❌ Gemini API returned null response body");
                return fallbackAnswer("Empty Gemini response");
            }

            String body = response.body().string();
            System.out.println("📊 Gemini API Response (first 500 chars): " + body.substring(0, Math.min(500, body.length())));

            JSONObject json = new JSONObject(body);

            // Check for API errors first
            if (json.has("error")) {
                String errorMsg = json.getJSONObject("error").optString("message", "Unknown error");
                System.out.println("❌ Gemini API Error: " + errorMsg);
                return fallbackAnswer("Gemini API Error: " + errorMsg);
            }

            if (!json.has("candidates")) {
                System.out.println("❌ Gemini response missing 'candidates' field. Available keys: " + json.keySet());
                System.out.println("📄 Full response: " + body);
                return fallbackAnswer("Invalid Gemini response - missing candidates");
            }

            JSONArray candidates = json.getJSONArray("candidates");
            
            if (candidates.isEmpty()) {
                System.out.println("❌ Gemini candidates array is empty");
                return fallbackAnswer("Gemini returned empty candidates");
            }

            JSONObject candidate = candidates.getJSONObject(0);
            
            if (!candidate.has("content")) {
                System.out.println("❌ Gemini candidate missing 'content' field");
                System.out.println("📄 Candidate keys: " + candidate.keySet());
                return fallbackAnswer("Invalid Gemini response - missing content");
            }

            JSONObject content = candidate.getJSONObject("content");
            
            if (!content.has("parts")) {
                System.out.println("❌ Gemini content missing 'parts' field");
                System.out.println("📄 Content keys: " + content.keySet());
                return fallbackAnswer("Invalid Gemini response - missing parts");
            }

            JSONArray parts = content.getJSONArray("parts");
            
            if (parts.isEmpty()) {
                System.out.println("❌ Gemini parts array is empty");
                return fallbackAnswer("Gemini returned empty parts");
            }

            String result = parts.getJSONObject(0).optString("text", "");
            
            if (result.isEmpty()) {
                System.out.println("❌ Gemini part missing or empty 'text' field");
                return fallbackAnswer("Gemini returned empty text");
            }

            System.out.println("✅ Gemini response parsed successfully. Length: " + result.length());
            return result.trim();
        } catch (Exception e) {
            System.out.println("❌ Exception parsing Gemini response: " + e.getMessage());
            return fallbackAnswer("Exception: " + e.getMessage());
        }
    }

    private String fallbackAnswer(String reason) {

        return "⚠️ AI service unavailable (" + reason + "). Please try again later.";
    }
}