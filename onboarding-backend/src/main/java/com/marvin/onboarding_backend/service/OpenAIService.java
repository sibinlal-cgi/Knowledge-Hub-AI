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

    public String askQuestion(String question, String context) {
        OkHttpClient client = new OkHttpClient();

        try {
            JSONObject payload = new JSONObject();
            payload.put("model", "gpt-3.5-turbo");

            JSONArray messages = new JSONArray();
            messages.put(new JSONObject().put("role", "system").put("content", "Use this context: " + context));
            messages.put(new JSONObject().put("role", "user").put("content", question));
            payload.put("messages", messages);

            Request request = new Request.Builder()
                    .url("https://api.openai.com/v1/chat/completions")
                    .addHeader("Authorization", "Bearer " + apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(RequestBody.create(payload.toString(), MediaType.get("application/json")))
                    .build();

            Response response = client.newCall(request).execute();
            String responseBody = response.body().string();
            JSONObject json = new JSONObject(responseBody);

            if (!json.has("choices")) {
                String errorMsg = json.optJSONObject("error").optString("message", "Unknown error");
                System.err.println("OpenAI error: " + errorMsg);
                return "I'm currently unable to access AI responses. Here's a fallback answer based on our onboarding documents:\n\n" +
                        generateFallbackAnswer(question, context);
            }

            return json.getJSONArray("choices")
                    .getJSONObject(0)
                    .getJSONObject("message")
                    .getString("content");

        } catch (Exception e) {
            System.err.println("OpenAI fallback triggered: " + e.getMessage());
            return "I'm currently unable to access AI responses. Here's a fallback answer based on our onboarding documents:\n\n" +
                    generateFallbackAnswer(question, context);
        }
    }

    private String generateFallbackAnswer(String question, String context) {
        if (context.toLowerCase().contains("leave policy") && question.toLowerCase().contains("leave")) {
            return "Our leave policy allows employees to take 20 days of paid leave annually.";
        }
        if (context.toLowerCase().contains("working hours") && question.toLowerCase().contains("hours")) {
            return "Standard working hours are 9 AM to 6 PM, Monday through Friday.";
        }
        return "Please refer to the onboarding documents or reach out to HR for more details.";
    }
}
