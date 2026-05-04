package com.marvin.onboarding_backend.rag.embedding;

import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.io.IOException;

import java.util.*;

@Service
public class EmbeddingService {

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.base.url}")
    private String baseUrl;

    @Value("${gemini.embedding.model}")
    private String embeddingModel;

    private final OkHttpClient client = new OkHttpClient();
    
    // Simple in-memory cache to avoid exceeding quota
    private final Map<String, List<Double>> embeddingCache = new HashMap<>();

    public List<Double> embed(String text) throws IOException {

        // Check cache first
        String cacheKey = text.hashCode() + ":" + text.substring(0, Math.min(50, text.length()));
        if (embeddingCache.containsKey(cacheKey)) {
            System.out.println("✅ Using cached embedding for text (hash: " + text.hashCode() + ")");
            return embeddingCache.get(cacheKey);
        }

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

            if (response.body() == null) {
                System.out.println("❌ Embedding API returned empty response");
                System.out.println("💡 Using fallback local embedding instead...");
                return generateLocalEmbedding(text);
            }

            String body = response.body().string();
            System.out.println("📊 Embedding API Response: " + body.substring(0, Math.min(200, body.length())));

            JSONObject json = new JSONObject(body);

            // Check if there's an error in the response
            if (json.has("error")) {
                JSONObject errorObj = json.getJSONObject("error");
                String errorMsg = errorObj.optString("message", "Unknown error");
                int errorCode = errorObj.optInt("code", 0);
                
                System.out.println("❌ Embedding API Error (Code: " + errorCode + "): " + errorMsg);
                
                // If quota exceeded (code 429), use fallback
                if (errorCode == 429 || errorMsg.toLowerCase().contains("quota") || errorMsg.toLowerCase().contains("exceeded")) {
                    System.out.println("💡 Using fallback local embedding instead...");
                    return generateLocalEmbedding(text);
                }
                throw new IOException("Embedding API Error: " + errorMsg);
            }

            // Try to extract embedding values
            JSONArray values;
            
            if (json.has("embedding")) {
                // Standard response format
                values = json.getJSONObject("embedding")
                        .getJSONArray("values");
            } else if (json.has("embeddings")) {
                // Alternative response format
                JSONArray embeddings = json.getJSONArray("embeddings");
                if (!embeddings.isEmpty()) {
                    values = embeddings.getJSONObject(0)
                            .getJSONArray("values");
                } else {
                    throw new IOException("No embeddings in response");
                }
            } else {
                System.out.println("❌ Unknown response format. Keys: " + json.keySet());
                System.out.println("❌ Full response: " + body);
                System.out.println("💡 Using fallback local embedding instead...");
                return generateLocalEmbedding(text);
            }

            List<Double> vector = new ArrayList<>();

            for (int i = 0; i < values.length(); i++) {
                vector.add(values.getDouble(i));
            }

            System.out.println("✅ Generated embedding with " + vector.size() + " dimensions");
            
            // Cache the result
            embeddingCache.put(cacheKey, vector);
            System.out.println("💾 Cached embedding. Total cache size: " + embeddingCache.size());
            
            return vector;
        } catch (IOException e) {
            // Fallback to local embedding on any IO error
            System.out.println("⚠️  Embedding API call failed: " + e.getMessage());
            System.out.println("💡 Using fallback local embedding instead...");
            return generateLocalEmbedding(text);
        }
    }

    /**
     * Generate a simple local embedding without API calls
     * Uses character frequency and word occurrence for semantic similarity
     */
    private List<Double> generateLocalEmbedding(String text) {
        System.out.println("🔧 Generating local embedding (no API call)");
        
        // Create a 384-dimensional embedding vector (similar to common models)
        List<Double> embedding = new ArrayList<>();
        
        // Use text characteristics to generate deterministic embedding
        String normalized = text.toLowerCase().replaceAll("[^a-z0-9\\s]", "");
        String[] words = normalized.split("\\s+");
        
        // Initialize vector
        for (int i = 0; i < 384; i++) {
            embedding.add(0.0);
        }
        
        // Simple hashing: distribute word indices across vector
        for (String word : words) {
            if (word.length() > 0) {
                int wordHash = Math.abs(word.hashCode());
                int startIdx = wordHash % (384 - 10);  // Leave some space
                
                for (int i = 0; i < Math.min(10, word.length()); i++) {
                    int idx = startIdx + i;
                    double charValue = (double) word.charAt(i) / 255.0;
                    embedding.set(idx, embedding.get(idx) + charValue * 0.1);
                }
            }
        }
        
        // Normalize the vector
        double magnitude = 0;
        for (Double v : embedding) {
            magnitude += v * v;
        }
        magnitude = Math.sqrt(magnitude);
        
        if (magnitude > 0) {
            for (int i = 0; i < embedding.size(); i++) {
                embedding.set(i, embedding.get(i) / magnitude);
            }
        }
        
        System.out.println("✅ Generated local embedding with " + embedding.size() + " dimensions");
        return embedding;
    }
    
    public int getCacheSize() {
        return embeddingCache.size();
    }
}

