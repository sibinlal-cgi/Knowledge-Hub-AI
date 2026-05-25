package com.marvin.onboarding.service.document;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.exception.CustomDocumentException;
import com.marvin.onboarding.model.DocumentStatus;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.rag.embedding.EmbeddingOrchestrator;
import com.marvin.onboarding.rag.embedding.EmbeddingService;
import com.marvin.onboarding.rag.chunking.ChunkingService;
import com.marvin.onboarding.rag.model.VectorDocument;
import com.marvin.onboarding.rag.model.VectorDocumentEntity;
import com.marvin.onboarding.rag.vectorstore.InMemoryVectorStore;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.repository.DocumentMetadataRepository;
import com.marvin.onboarding.repository.VectorDocumentRepository;
import com.marvin.onboarding.util.ChecksumUtil;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Core document ingestion service.
 * <p>
 * RESPONSIBILITY: Orchestrates the full ingestion pipeline.
 * Delegates to:
 * - FileParserUtil     → text extraction
 * - ChecksumUtil       → SHA-256 checksums
 * - ChunkingService    → chunking (reused, unchanged)
 * - EmbeddingService   → embedding generation
 * - InMemoryVectorStore→ RAM storage for fast retrieval
 * <p>
 * FLOW:
 * 1.  Validate file
 * 2.  Extract text
 * 3.  Generate file checksum (SHA-256)
 * 4.  Duplicate document check → reject if same checksum exists
 * 5.  Create document version (new or increment)
 * 6.  Save DocumentMetadata (status: PROCESSING)
 * 7.  Chunk text using ChunkingService
 * 8.  For each chunk:
 * a. Generate chunk checksum (SHA-256)
 * b. Check duplicate chunk → reuse embedding if exists
 * c. Save to document_chunks
 * d. Generate embedding (only if new chunk)
 * e. Save to vector_documents
 * f. Add to InMemoryVectorStore
 * 9.  Mark DocumentMetadata as READY
 * 10. Return IngestionResult
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentIngestionOrchestrator {

    private final VectorDocumentRepository vectorRepository;
    private final ChunkingService chunkingService;
    private final EmbeddingService embeddingService;
    private final InMemoryVectorStore vectorStore;
    private final DocumentUploadService documentUploadService;
    private final DocumentStatusService documentStatusService;
    private final EmbeddingOrchestrator embeddingOrchestrator;

    // =========================================================================
    // STARTUP — load from DB only, zero API calls
    // =========================================================================

    /**
     * On every app startup:
     * Load all latest-version embeddings from PostgreSQL → RAM.
     * No chunking, no embedding API calls.
     * Chatbot works immediately after startup.
     */
    @PostConstruct
    public void loadEmbeddingsOnStartup() {
        log.info("\n" + "=".repeat(60));
        log.info("STARTUP — Loading embeddings from DB into RAM");
        log.info("=".repeat(60));

        List<VectorDocumentEntity> entities = vectorRepository.findAllLatestVersions();

        if (entities.isEmpty()) {
            log.info("No embeddings in DB.");
            log.info("Call POST /api/documents/ingest to ingest documents.");
        } else {
            for (VectorDocumentEntity entity : entities) {
                List<Double> embedding = deserializeEmbedding(entity.getEmbeddingJson());
                vectorStore.add(new VectorDocument(
                        entity.getChunkText(), entity.getSource(), embedding));
            }
            log.info("Loaded " + entities.size()
                    + " chunks into RAM. Chatbot ready!");
        }
        log.info("=".repeat(60) + "\n");
    }

    // =========================================================================
    // RELOAD — refresh RAM from DB without re-embedding
    // =========================================================================

    public int reloadFromDB() {
        vectorStore.clear();
        List<VectorDocumentEntity> entities = vectorRepository.findAllLatestVersions();
        for (VectorDocumentEntity entity : entities) {
            List<Double> embedding = deserializeEmbedding(entity.getEmbeddingJson());
            vectorStore.add(new VectorDocument(
                    entity.getChunkText(), entity.getSource(), embedding));
        }
        log.info("Reloaded " + vectorStore.getDocumentCount()
                + " chunks from DB into RAM");
        return vectorStore.getDocumentCount();
    }

    // =========================================================================
    // MAIN INGESTION — called via POST /api/documents/ingest
    // =========================================================================

    @Transactional
    public IngestionResult ingest(MultipartFile file) {

        UUID documentId = null;
        try {
            SourceDocument sourceDocument = documentUploadService.processDocument(file);
            documentId = sourceDocument.documentId();
            List<DocumentChunk> chunkTexts = chunkingService.chunkDocument(sourceDocument);
            log.info("------------------Created " + chunkTexts.size() + " chunks-----------");

            // Proceed embeddings
            embeddingOrchestrator.processEmbeddingsAsync(documentId, chunkTexts);

            // ── Step 9: Mark READY ────────────────────────────────────────────────
            // Todo: Enable JPA auditing
            documentStatusService.updateDocumentStatus(documentId, DocumentStatus.READY);

            log.info("\n" + "=".repeat(60));
            log.info("INGESTION COMPLETE: " + sourceDocument.documentName() + " v" + sourceDocument.version());
            log.info("=".repeat(60) + "\n");

            return IngestionResult.success(
                    documentId, sourceDocument.documentName(), sourceDocument.version(), sourceDocument.checkSum(),
                    chunkTexts.size(), 1, 1);
        } catch (Exception ex) {
            log.error("Unable to proceed with document ingestion:" + ex.toString());
            if (documentId != null) documentStatusService.updateDocumentStatus(documentId, DocumentStatus.FAILED);
            throw new CustomDocumentException("Unable to proceed with document ingestion");
        }
    }

    private List<Double> generateEmbedding(String text) {
        try {
            return embeddingService.embed(text);
        } catch (IOException e) {
            throw new IngestionException("Embedding generation failed: " + e.getMessage());
        }
    }

    private String serializeEmbedding(List<Double> embedding) {
        return embedding.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    private List<Double> deserializeEmbedding(String json) {
        String[] parts = json.split(",");
        List<Double> result = new ArrayList<>(parts.length);
        for (String part : parts) {
            result.add(Double.parseDouble(part.trim()));
        }
        return result;
    }
}