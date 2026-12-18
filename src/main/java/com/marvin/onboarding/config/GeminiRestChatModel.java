package com.marvin.onboarding.config;

import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import dev.langchain4j.model.output.Response;
import lombok.extern.slf4j.Slf4j;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.List;

/**
 * Gemini chat model backed by our own OkHttpClient.
 *
 * Replaces LangChain4j's GoogleAiGeminiChatModel (0.35.0), which only sets OkHttp's callTimeout
 * and leaves the read timeout at OkHttp's 10s default, so slow Gemini responses always failed after 10s.
 */
@Slf4j
public class GeminiRestChatModel implements ChatLanguageModel {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final long RETRY_BACKOFF_MS = 1000;

    private final OkHttpClient client;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final Double temperature;
    private final Integer maxOutputTokens;

    public GeminiRestChatModel(OkHttpClient client, String baseUrl, String apiKey, String model,
                               Double temperature, Integer maxOutputTokens) {
        this.client = client;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        this.temperature = temperature;
        this.maxOutputTokens = maxOutputTokens;
    }

    @Override
    public Response<AiMessage> generate(List<ChatMessage> messages) {
        String payload = buildPayload(messages).toString();
        try {
            return Response.from(AiMessage.from(callWithSingleRetry(payload)));
        } catch (IOException e) {
            throw new RuntimeException("Gemini API call failed: " + e.getClass().getSimpleName() + " " + e.getMessage(), e);
        }
    }

    private String callWithSingleRetry(String payload) throws IOException {
        try {
            return call(payload);
        } catch (InterruptedIOException | RetryableGeminiException e) {
            // Timeouts and 503 UNAVAILABLE are usually transient; 429 quota errors are never retried.
            log.warn("Gemini call failed ({}), retrying once", e.getMessage());
            sleepBeforeRetry();
            return call(payload);
        }
    }

    private String call(String payload) throws IOException {
        Request request = new Request.Builder()
                .url(baseUrl + "/models/" + model + ":generateContent")
                .addHeader("x-goog-api-key", apiKey)
                .post(RequestBody.create(payload, JSON))
                .build();

        long start = System.currentTimeMillis();
        try (okhttp3.Response response = client.newCall(request).execute()) {
            String body = response.body() != null ? response.body().string() : "";
            log.info("Gemini responded with HTTP {} in {} ms", response.code(), System.currentTimeMillis() - start);

            if (!response.isSuccessful()) {
                String message = describeError(response.code(), body);
                if (response.code() == 503) {
                    throw new RetryableGeminiException(message);
                }
                throw new RuntimeException(message);
            }
            return extractText(body);
        }
    }

    private JSONObject buildPayload(List<ChatMessage> messages) {
        JSONObject payload = new JSONObject();
        JSONArray contents = new JSONArray();
        StringBuilder systemText = new StringBuilder();

        for (ChatMessage message : messages) {
            if (message instanceof SystemMessage systemMessage) {
                systemText.append(systemMessage.text()).append("\n");
            } else if (message instanceof UserMessage userMessage) {
                contents.put(content("user", userMessage.singleText()));
            } else if (message instanceof AiMessage aiMessage && aiMessage.text() != null) {
                contents.put(content("model", aiMessage.text()));
            }
        }

        if (!systemText.isEmpty()) {
            payload.put("system_instruction", new JSONObject()
                    .put("parts", new JSONArray().put(new JSONObject().put("text", systemText.toString().trim()))));
        }
        payload.put("contents", contents);

        JSONObject generationConfig = new JSONObject();
        if (temperature != null) {
            generationConfig.put("temperature", temperature);
        }
        if (maxOutputTokens != null) {
            generationConfig.put("maxOutputTokens", maxOutputTokens);
        }
        payload.put("generationConfig", generationConfig);
        return payload;
    }

    private static JSONObject content(String role, String text) {
        return new JSONObject()
                .put("role", role)
                .put("parts", new JSONArray().put(new JSONObject().put("text", text)));
    }

    private static String extractText(String body) {
        JSONObject json = new JSONObject(body);
        JSONArray candidates = json.optJSONArray("candidates");
        if (candidates == null || candidates.isEmpty()) {
            throw new RuntimeException("Gemini returned no candidates: " + abbreviate(body));
        }

        JSONObject candidate = candidates.getJSONObject(0);
        JSONObject content = candidate.optJSONObject("content");
        JSONArray parts = content != null ? content.optJSONArray("parts") : null;
        if (parts == null) {
            throw new RuntimeException("Gemini returned no content (finishReason="
                    + candidate.optString("finishReason", "unknown") + ")");
        }

        StringBuilder text = new StringBuilder();
        for (int i = 0; i < parts.length(); i++) {
            JSONObject part = parts.getJSONObject(i);
            if (!part.optBoolean("thought", false)) {
                text.append(part.optString("text", ""));
            }
        }
        return text.toString();
    }

    private static String describeError(int httpCode, String body) {
        try {
            JSONObject error = new JSONObject(body).getJSONObject("error");
            return String.format("Gemini API error: %s (code %d) %s",
                    error.optString("status"), error.optInt("code", httpCode), error.optString("message"));
        } catch (Exception e) {
            return "Gemini API error: HTTP " + httpCode + " " + abbreviate(body);
        }
    }

    private static String abbreviate(String text) {
        return text.length() > 500 ? text.substring(0, 500) + "..." : text;
    }

    private static void sleepBeforeRetry() throws InterruptedIOException {
        try {
            Thread.sleep(RETRY_BACKOFF_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new InterruptedIOException("Interrupted before Gemini retry");
        }
    }

    private static class RetryableGeminiException extends IOException {
        RetryableGeminiException(String message) {
            super(message);
        }
    }
}
