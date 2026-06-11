package com.marvin.onboarding.service.search;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.model.ChunkEmbedding;
import com.marvin.onboarding.model.RetrievedChunk;
import com.marvin.onboarding.rag.reranking.IRerankingService;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.repository.VectorEmbeddingsRepository;
import com.marvin.onboarding.util.VectorUtility;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Enterprise-grade service to evaluate and benchmark different reranker implementations
 * on accuracy, overlap, and search latency.
 */
@Service
@Slf4j
public class RerankerBenchmarkService {

    private final EmbeddingModel embeddingModel;
    private final VectorEmbeddingsRepository vectorEmbeddingsRepository;
    private final DocumentChunkRepository documentChunkRepository;
    private final IRerankingService localHybridReranker;
    private final IRerankingService googleRanker;

    @Value("${marvin.search.stage1-top-k:30}")
    private int stage1TopK;

    @Value("${marvin.search.final-top-k:5}")
    private int finalTopK;

    public RerankerBenchmarkService(
            EmbeddingModel embeddingModel,
            VectorEmbeddingsRepository vectorEmbeddingsRepository,
            DocumentChunkRepository documentChunkRepository,
            @Qualifier("localHybridReranker") IRerankingService localHybridReranker,
            @Qualifier("googleRanker") IRerankingService googleRanker) {
        this.embeddingModel = embeddingModel;
        this.vectorEmbeddingsRepository = vectorEmbeddingsRepository;
        this.documentChunkRepository = documentChunkRepository;
        this.localHybridReranker = localHybridReranker;
        this.googleRanker = googleRanker;
    }

    public Map<String, Object> runBenchmark(String query) {
        log.info("Starting reranking benchmark for query: '{}'", query);

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("query", query);

        try {
            // 1. Generate query embedding and fetch candidates (Stage 1)
            long embeddingStart = System.currentTimeMillis();
            Embedding queryEmbedding = embeddingModel.embed(query).content();
            long embeddingDuration = System.currentTimeMillis() - embeddingStart;

            if (queryEmbedding == null) {
                report.put("status", "ERROR");
                report.put("message", "Failed to generate query embedding.");
                return report;
            }

            String vectorString = VectorUtility.toPgVectorString(queryEmbedding.vector());
            List<ChunkEmbedding> similarEmbeddings = vectorEmbeddingsRepository.findTopKSimilar(vectorString, stage1TopK);

            if (similarEmbeddings == null || similarEmbeddings.isEmpty()) {
                report.put("status", "SUCCESS");
                report.put("message", "No Stage-1 candidate documents found in vector store.");
                report.put("candidatesCount", 0);
                return report;
            }

            List<UUID> chunkIds = similarEmbeddings.stream()
                    .map(ChunkEmbedding::chunkId)
                    .toList();

            List<DocumentChunk> chunkEntities = documentChunkRepository.findAllById(chunkIds);
            Map<UUID, DocumentChunk> chunkMap = chunkEntities.stream()
                    .collect(Collectors.toMap(DocumentChunk::getId, val -> val));

            List<RetrievedChunk> candidates = new ArrayList<>();
            for (ChunkEmbedding semb : similarEmbeddings) {
                DocumentChunk chunk = chunkMap.get(semb.chunkId());
                if (chunk == null) continue;
                candidates.add(RetrievedChunk.builder()
                        .chunkId(chunk.getId())
                        .documentId(chunk.getDocumentId())
                        .content(chunk.getChunkText())
                        .score(semb.score()) // original retrieval score
                        .documentName(chunk.getDocumentName())
                        .build());
            }

            report.put("stage1CandidatesCount", candidates.size());
            report.put("embeddingLatencyMs", embeddingDuration);

            // 2. Local Hybrid Reranker Execution
            long localStart = System.currentTimeMillis();
            List<RetrievedChunk> localResults = localHybridReranker.rerank(query, deepCopy(candidates));
            long localDuration = System.currentTimeMillis() - localStart;

            // Limit to top K
            List<RetrievedChunk> localTopK = localResults.stream().limit(finalTopK).toList();

            // 3. Google Ranker Execution
            long googleStart = System.currentTimeMillis();
            List<RetrievedChunk> googleResults = googleRanker.rerank(query, deepCopy(candidates));
            long googleDuration = System.currentTimeMillis() - googleStart;

            // Limit to top K
            List<RetrievedChunk> googleTopK = googleResults.stream().limit(finalTopK).toList();

            // 4. Compile detailed results for Local Hybrid
            List<Map<String, Object>> localFormatted = formatResults(localTopK);
            Map<String, Object> localMetrics = new LinkedHashMap<>();
            localMetrics.put("latencyMs", localDuration);
            localMetrics.put("results", localFormatted);
            report.put("localHybrid", localMetrics);

            // 5. Compile detailed results for Google Ranker
            List<Map<String, Object>> googleFormatted = formatResults(googleTopK);
            Map<String, Object> googleMetrics = new LinkedHashMap<>();
            googleMetrics.put("latencyMs", googleDuration);
            googleMetrics.put("results", googleFormatted);
            report.put("googleRanker", googleMetrics);

            // 6. Compute Overlap Metrics (Top-K / Jaccard)
            Set<UUID> localIds = localTopK.stream().map(RetrievedChunk::getChunkId).collect(Collectors.toSet());
            Set<UUID> googleIds = googleTopK.stream().map(RetrievedChunk::getChunkId).collect(Collectors.toSet());

            Set<UUID> intersection = new HashSet<>(localIds);
            intersection.retainAll(googleIds);

            Set<UUID> union = new HashSet<>(localIds);
            union.addAll(googleIds);

            double jaccard = union.isEmpty() ? 0.0 : (double) intersection.size() / union.size();

            Map<String, Object> comparisonMetrics = new LinkedHashMap<>();
            comparisonMetrics.put("overlapCount", intersection.size());
            comparisonMetrics.put("overlapPercentage", localTopK.isEmpty() ? 0.0 : ((double) intersection.size() / finalTopK) * 100.0);
            comparisonMetrics.put("jaccardSimilarity", jaccard);
            comparisonMetrics.put("targetFinalTopK", finalTopK);
            report.put("metrics", comparisonMetrics);

            report.put("status", "SUCCESS");

        } catch (Exception e) {
            log.error("Error running reranking benchmark", e);
            report.put("status", "ERROR");
            report.put("message", e.getMessage());
        }

        return report;
    }

    private List<RetrievedChunk> deepCopy(List<RetrievedChunk> original) {
        return original.stream()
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

    private List<Map<String, Object>> formatResults(List<RetrievedChunk> chunks) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk rc = chunks.get(i);
            Map<String, Object> map = new LinkedHashMap<>();
            map.put("rank", i + 1);
            map.put("chunkId", rc.getChunkId());
            map.put("documentName", rc.getDocumentName());
            map.put("stage1Score", rc.getFirstStageScore() != null ? rc.getFirstStageScore() : rc.getScore());
            map.put("rerankedScore", rc.getScore());
            String snippet = rc.getContent();
            if (snippet != null && snippet.length() > 150) {
                snippet = snippet.substring(0, 150) + "...";
            }
            map.put("snippet", snippet);
            list.add(map);
        }
        return list;
    }
}
