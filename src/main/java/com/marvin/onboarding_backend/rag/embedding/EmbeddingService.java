package com.marvin.onboarding_backend.rag.embedding;

import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.io.IOException;

import java.util.ArrayList;
import java.util.List;

@Service
public class EmbeddingService {

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.base.url}")
    private String baseUrl;

    @Value("${gemini.embedding.model}")
    private String embeddingModel;

    private final OkHttpClient client = new OkHttpClient();

    public List<Double> embed(String text) throws IOException {

        JSONObject payload = new JSONObject();

        payload.put("model", "models/" + embeddingModel);

        JSONArray parts = new JSONArray();
        parts.put(new JSONObject().put("text", text));

        JSONObject content = new JSONObject();
        content.put("parts", parts);

        payload.put("content", content);

        String url =
                baseUrl + "/models/" + embeddingModel + ":embedContent?key=" + apiKey;

        Request request = new Request.Builder()
                .url(url)
                .post(RequestBody.create(
                        payload.toString(),
                        MediaType.get("application/json")))
                .build();

        try (Response response = client.newCall(request).execute()) {

            String body = response.body().string();

            JSONObject json = new JSONObject(body);

            JSONArray values =
                    json.getJSONObject("embedding")
                            .getJSONArray("values");

            List<Double> vector = new ArrayList<>();

            for (int i = 0; i < values.length(); i++) {
                vector.add(values.getDouble(i));
            }

            return vector;
        }
    }
}