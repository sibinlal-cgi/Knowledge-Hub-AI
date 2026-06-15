package com.marvin.onboarding.service.search;

import com.marvin.onboarding.constants.Constants;
import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.enums.RerankingType;
import com.marvin.onboarding.exception.CustomOnboardingException;
import com.marvin.onboarding.model.ChunkEmbedding;
import com.marvin.onboarding.model.RetrievedChunk;
import com.marvin.onboarding.model.SemanticSearchResponse;
import com.marvin.onboarding.rag.reranking.IRerankingService;
import com.marvin.onboarding.rag.reranking.RerankingStrategyFactory;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.repository.VectorEmbeddingsRepository;
import com.marvin.onboarding.util.VectorUtility;
import dev.langchain4j.data.embedding.Embedding;
import dev.langchain4j.model.embedding.EmbeddingModel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class SemanticSearchService {

    private final EmbeddingModel embeddingModel;
    private final VectorEmbeddingsRepository vectorEmbeddingsRepository;
    private final DocumentChunkRepository documentChunkRepository;
    private final RerankingStrategyFactory rerankingStrategyFactory;

    @Value("${marvin.search.stage1-top-k:30}")
    private int stage1TopK;

    @Value("${marvin.search.final-top-k:5}")
    private int finalTopK;

    @Value("${marvin.reranking.type:local-hybrid}")
    private String defaultRerankingType;

    public SemanticSearchResponse search(String query) {
        RerankingType type = RerankingType.fromString(defaultRerankingType);
        return search(query, type);
    }

    public SemanticSearchResponse search(String query, RerankingType rerankingType) {

        List<RetrievedChunk> results = new ArrayList<>();
        try {
            Embedding queryEmbedding = embeddingModel.embed(query).content();
            if(queryEmbedding != null) {
                String vectorString = VectorUtility.toPgVectorString(queryEmbedding.vector());
                
                // STAGE 1: Fetch candidate pool using vector similarity
                List<ChunkEmbedding> similarEmbeddings = vectorEmbeddingsRepository
                        .findTopKSimilar(vectorString, stage1TopK);
                        
                if (similarEmbeddings == null || similarEmbeddings.isEmpty()) {
                    log.warn("No similar embeddings found for query: {}", query);
                    return SemanticSearchResponse.builder()
                            .query(query)
                            .chunks(results) // empty list
                            .build();
                }

                List<UUID> chunkIds = similarEmbeddings.stream()
                        .map(ChunkEmbedding::chunkId)
                        .toList();

                Map<UUID, DocumentChunk> chunkMap = extractChunkMap(chunkIds);
                List<RetrievedChunk> candidates = new ArrayList<>();
                for (int i = 0; i < similarEmbeddings.size(); i++) {
                    ChunkEmbedding embedding = similarEmbeddings.get(i);
                    DocumentChunk chunk = chunkMap.get(embedding.chunkId());
                    if (chunk == null) continue;
                    candidates.add(RetrievedChunk.builder()
                            .chunkId(chunk.getId())
                            .documentId(chunk.getDocumentId())
                            .content(chunk.getChunkText())
                            .score(embedding.score())
                            .documentName(chunk.getDocumentName())
                            .build());
                }

                // STAGE 2: Apply selected Reranking Strategy
                IRerankingService rerankingService = rerankingStrategyFactory.getRerankingStrategy(rerankingType);
                List<RetrievedChunk> rerankedCandidates = rerankingService.rerank(query, candidates);

                // STAGE 3: Truncate to final subset size
                results = rerankedCandidates.stream()
                        .limit(finalTopK)
                        .toList();
            }
        } catch (Exception ex) {
            log.error("Error during semantic search for query: {}", query, ex);
            if (ex instanceof CustomOnboardingException) {
                throw (CustomOnboardingException) ex;
            }
            throw new CustomOnboardingException("Unable to proceed with user chat: " + ex.getMessage(), ex);
        }
        
        log.info("Semantic search completed for query: {} using reranking strategy: {}", query, rerankingType);
        log.info("--- Final Retrieved Chunks (Top {}) ---", results.size());
        for (int i = 0; i < results.size(); i++) {
            RetrievedChunk rc = results.get(i);
            String snippet = rc.getContent().length() > 100 
                    ? rc.getContent().substring(0, 100).replace("\n", " ") + "..." 
                    : rc.getContent().replace("\n", " ");
            log.info("[{}] Score: {} | DocID: {} | Content: {}", 
                     i + 1, String.format("%.4f", rc.getScore()), rc.getDocumentId(), snippet);
        }
        log.info("----------------------------------");

        return SemanticSearchResponse.builder()
                .query(query)
                .chunks(results)
                .build();
    }

    private Map<UUID, DocumentChunk> extractChunkMap(List<UUID> chunkIds) {
        List<DocumentChunk> chunkEntities = documentChunkRepository.findAllById(chunkIds);
        return chunkEntities.stream()
                .collect(Collectors.toMap(DocumentChunk::getId, val -> val));
    }
}
