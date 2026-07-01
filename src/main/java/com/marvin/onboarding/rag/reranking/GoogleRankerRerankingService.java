package com.marvin.onboarding.rag.reranking;

import com.marvin.onboarding.model.RetrievedChunk;
import com.google.auth.oauth2.GoogleCredentials;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.json.JSONArray;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * Production-grade Google Vertex AI Ranking API (Discovery Engine Reranker) Service.
 * Re-scores candidates using Google's state-of-the-art semantic ranking models.
 * Authenticates using Google Application Default Credentials (ADC) or a local Service Account JSON key.
 */
@Service("googleRanker")
@Slf4j
public class GoogleRankerRerankingService implements IRerankingService {

    private final OkHttpClient httpClient;

    @Value("${marvin.reranking.google-ranker.project-id:}")
    private String projectId;

    @Value("${marvin.reranking.google-ranker.location:global}")
    private String location;

    @Value("${marvin.reranking.google-ranker.ranking-config:default_ranking_config}")
    private String rankingConfig;

    @Value("${marvin.reranking.google-ranker.model:semantic-ranker-default@latest}")
    private String modelName;

    @Value("${marvin.reranking.google-ranker.credentials-path:}")
    private String credentialsPath;

    @Value("${marvin.reranking.google-ranker.max-characters-per-chunk:2048}")
    private int maxCharactersPerChunk;

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final String CLOUD_PLATFORM_SCOPE = "https://www.googleapis.com/auth/cloud-platform";

    private GoogleCredentials credentials;

    public GoogleRankerRerankingService(
            OkHttpClient baseHttpClient,
            @Value("${marvin.reranking.google-ranker.connect-timeout-seconds:10}") int connectTimeout,
            @Value("${marvin.reranking.google-ranker.read-timeout-seconds:30}") int readTimeout) {
        // Reuse base client but specialize timeouts for Google Ranker API
        this.httpClient = baseHttpClient.newBuilder()
                .connectTimeout(connectTimeout, TimeUnit.SECONDS)
                .readTimeout(readTimeout, TimeUnit.SECONDS)
                .build();
    }

    private synchronized GoogleCredentials getCredentials() throws IOException {
        if (credentials == null) {
            if (credentialsPath != null && !credentialsPath.trim().isEmpty()) {
                log.info("Loading Google credentials from file path: {}", credentialsPath);
                credentials = GoogleCredentials.fromStream(new FileInputStream(credentialsPath))
                        .createScoped(Collections.singletonList(CLOUD_PLATFORM_SCOPE));
            } else {
                log.info("Loading Google credentials via Application Default Credentials (ADC)...");
                credentials = GoogleCredentials.getApplicationDefault()
                        .createScoped(Collections.singletonList(CLOUD_PLATFORM_SCOPE));
            }
        }
        return credentials;
    }

    String fetchAccessToken() throws IOException {
        GoogleCredentials creds = getCredentials();
        creds.refreshIfExpired();
        if (creds.getAccessToken() == null) {
            creds.refresh();
        }
        return creds.getAccessToken().getTokenValue();
    }

    @Override
    public List<RetrievedChunk> rerank(String query, List<RetrievedChunk> candidates) {
        if (candidates == null || candidates.isEmpty() || query == null || query.isBlank()) {
            return candidates;
        }

        if (projectId == null || projectId.trim().isEmpty()) {
            log.warn("Google Ranker project ID is not configured. Falling back to un-reranked candidates.");
            return preserveOriginalScores(candidates);
        }

        long startTime = System.currentTimeMillis();

        try {
            // 1. Map candidate chunks to Google Record schema (respecting 512-token/max-chars limit)
            JSONArray recordsArray = new JSONArray();
            Map<String, RetrievedChunk> chunkLookupMap = new HashMap<>();

            for (RetrievedChunk rc : candidates) {
                String id = rc.getChunkId().toString();
                chunkLookupMap.put(id, rc);

                // Truncate text content to protect 512-token Vertex limits safely
                String content = rc.getContent();
                if (content != null && content.length() > maxCharactersPerChunk) {
                    content = content.substring(0, maxCharactersPerChunk);
                }

                JSONObject record = new JSONObject();
                record.put("id", id);
                record.put("title", rc.getDocumentName() != null ? rc.getDocumentName() : "");
                record.put("content", content != null ? content : "");
                recordsArray.put(record);
            }

            // 2. Build the request body
            JSONObject requestBodyJson = new JSONObject();
            requestBodyJson.put("model", modelName);
            requestBodyJson.put("query", query);
            requestBodyJson.put("records", recordsArray);
            requestBodyJson.put("ignoreRecordDetailsInResponse", false);

            // 3. Obtain OAuth Access Token
            String accessToken = fetchAccessToken();

            // 4. Construct url and HTTP Request
            String url = String.format(
                    "https://discoveryengine.googleapis.com/v1/projects/%s/locations/%s/rankingConfigs/%s:rank",
                    projectId, location, rankingConfig
            );

            Request request = new Request.Builder()
                    .url(url)
                    .addHeader("Authorization", "Bearer " + accessToken)
                    .addHeader("Content-Type", "application/json")
                    .post(RequestBody.create(requestBodyJson.toString(), JSON))
                    .build();

            // 5. Execute HTTP request
            try (Response response = httpClient.newCall(request).execute()) {
                if (!response.isSuccessful()) {
                    String errorBody = response.body() != null ? response.body().string() : "No response body";
                    log.error("Google Ranker API returned error code {}: {}", response.code(), errorBody);
                    return preserveOriginalScores(candidates);
                }

                String responseBody = response.body() != null ? response.body().string() : "";
                if (responseBody.trim().isEmpty()) {
                    log.error("Google Ranker API returned empty response body.");
                    return preserveOriginalScores(candidates);
                }

                // 6. Parse and map back response
                JSONObject responseJson = new JSONObject(responseBody);
                JSONArray returnedRecords = responseJson.optJSONArray("records");
                if (returnedRecords == null || returnedRecords.isEmpty()) {
                    log.warn("Google Ranker API returned zero records. Using fallback.");
                    return preserveOriginalScores(candidates);
                }

                List<RetrievedChunk> rerankedResults = new ArrayList<>();
                for (int i = 0; i < returnedRecords.length(); i++) {
                    JSONObject recordObj = returnedRecords.getJSONObject(i);
                    String id = recordObj.getString("id");
                    double score = recordObj.optDouble("score", 0.0);

                    RetrievedChunk original = chunkLookupMap.get(id);
                    if (original != null) {
                        rerankedResults.add(RetrievedChunk.builder()
                                .chunkId(original.getChunkId())
                                .documentId(original.getDocumentId())
                                .documentName(original.getDocumentName())
                                .content(original.getContent())
                                .score(score) // Google's reranked score
                                .firstStageScore(original.getFirstStageScore() != null ? original.getFirstStageScore() : original.getScore()) // Preserve Stage 1 Score
                                .build());
                    }
                }

                // If some records weren't returned or matched, append any missing candidates at the end with their original score
                if (rerankedResults.size() < candidates.size()) {
                    Set<UUID> addedIds = rerankedResults.stream().map(RetrievedChunk::getChunkId).collect(Collectors.toSet());
                    for (RetrievedChunk rc : candidates) {
                        if (!addedIds.contains(rc.getChunkId())) {
                            rerankedResults.add(RetrievedChunk.builder()
                                    .chunkId(rc.getChunkId())
                                    .documentId(rc.getDocumentId())
                                    .documentName(rc.getDocumentName())
                                    .content(rc.getContent())
                                    .score(0.0)
                                    .firstStageScore(rc.getFirstStageScore() != null ? rc.getFirstStageScore() : rc.getScore())
                                    .build());
                        }
                    }
                }

                long duration = System.currentTimeMillis() - startTime;
                log.info("Google Semantic Ranker completed successfully in {} ms for {} candidates", duration, candidates.size());
                return rerankedResults;
            }

        } catch (Exception e) {
            log.error("Exception occurred during Google Ranker Reranking. Falling back.", e);
            return preserveOriginalScores(candidates);
        }
    }

    private List<RetrievedChunk> preserveOriginalScores(List<RetrievedChunk> candidates) {
        return candidates.stream()
                .map(rc -> RetrievedChunk.builder()
                        .chunkId(rc.getChunkId())
                        .documentId(rc.getDocumentId())
                        .documentName(rc.getDocumentName())
                        .content(rc.getContent())
                        .score(rc.getScore())
                        .firstStageScore(rc.getFirstStageScore() != null ? rc.getFirstStageScore() : rc.getScore())
                        .build())
                .collect(Collectors.toList());
    }
}
