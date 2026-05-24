package com.marvin.onboarding.service.document;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.entity.DocumentMetadata;
import com.marvin.onboarding.entity.DocumentMetadata.DocumentStatus;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.rag.embedding.EmbeddingService;
import com.marvin.onboarding.rag.ingestion.ChunkingService;
import com.marvin.onboarding.rag.model.VectorDocument;
import com.marvin.onboarding.rag.model.VectorDocumentEntity;
import com.marvin.onboarding.rag.vectorstore.InMemoryVectorStore;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.repository.DocumentMetadataRepository;
import com.marvin.onboarding.repository.VectorDocumentRepository;
import com.marvin.onboarding.util.ChecksumUtil;
import com.marvin.onboarding.util.FileParserUtil;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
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
public class DocumentIngestionOrchestrator {

    private final DocumentMetadataRepository metadataRepository;
    private final DocumentChunkRepository chunkRepository;
    private final VectorDocumentRepository vectorRepository;
    private final ChunkingService chunkingService;
    private final EmbeddingService embeddingService;
    private final ChecksumUtil checksumUtil;
    private final InMemoryVectorStore vectorStore;
    private final DocumentUploadService documentUploadService;
    private final DocumentStatusService documentStatusService;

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
        System.out.println("\n" + "=".repeat(60));
        System.out.println("STARTUP — Loading embeddings from DB into RAM");
        System.out.println("=".repeat(60));

        List<VectorDocumentEntity> entities = vectorRepository.findAllLatestVersions();

        if (entities.isEmpty()) {
            System.out.println("No embeddings in DB.");
            System.out.println("Call POST /api/documents/ingest to ingest documents.");
        } else {
            for (VectorDocumentEntity entity : entities) {
                List<Double> embedding = deserializeEmbedding(entity.getEmbeddingJson());
                vectorStore.add(new VectorDocument(
                        entity.getChunkText(), entity.getSource(), embedding));
            }
            System.out.println("Loaded " + entities.size()
                    + " chunks into RAM. Chatbot ready!");
        }
        System.out.println("=".repeat(60) + "\n");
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
        System.out.println("Reloaded " + vectorStore.getDocumentCount()
                + " chunks from DB into RAM");
        return vectorStore.getDocumentCount();
    }

    // =========================================================================
    // MAIN INGESTION — called via POST /api/documents/ingest
    // =========================================================================

    @Transactional
    public IngestionResult ingest(MultipartFile file) {

        SourceDocument sourceDocument = documentUploadService.processDocument(file);

        // ── Step 7: Chunk the document ───────────────────────────────────────
        // Reusing existing ChunkingService — unchanged as requested
        List<String> chunkTexts = chunkingService.chunkDocument(sourceDocument.content());
        System.out.println("Created " + chunkTexts.size() + " chunks");

        int newEmbeddings = 0;
        int reusedEmbeddings = 0;

        // ── Step 8: Process each chunk ───────────────────────────────────────
        for (int i = 0; i < chunkTexts.size(); i++) {
            String chunkText = chunkTexts.get(i);

            // 8a. Generate chunk checksum (SHA-256)
            String chunkChecksum = checksumUtil.sha256(chunkText);

            // 8b. Check for duplicate chunk → reuse embedding if exists
            List<Double> embedding;
            Optional<DocumentChunk> existingChunk =
                    chunkRepository.findFirstByChunkChecksum(chunkChecksum);

            if (existingChunk.isPresent()) {
                // Chunk text is identical to a previously embedded chunk
                VectorDocumentEntity existingVector =
                        vectorRepository.findByChunkId(existingChunk.get().getId());

                if (existingVector != null) {
                    // Reuse existing embedding — no API call needed
                    embedding = deserializeEmbedding(existingVector.getEmbeddingJson());
                    reusedEmbeddings++;
                    System.out.println("Reused embedding chunk " + i);
                } else {
                    embedding = generateEmbedding(chunkText);
                    newEmbeddings++;
                }
            } else {
                // 8d. New chunk — generate embedding via Gemini API
                embedding = generateEmbedding(chunkText);
                newEmbeddings++;
            }

            // 8c. Save chunk to document_chunks table
            DocumentChunk chunk = new DocumentChunk(
                    sourceDocument.documentId(), sourceDocument.version(), i, chunkText, chunkChecksum);
            chunkRepository.save(chunk);

            // 8e. Save embedding to vector_documents table
            String embeddingJson = serializeEmbedding(embedding);
            VectorDocumentEntity vectorEntity = new VectorDocumentEntity(
                    sourceDocument.documentId(), chunk.getId(), sourceDocument.version(),
                    sourceDocument.documentName(), chunkText, embeddingJson, chunkChecksum);
            vectorRepository.save(vectorEntity);

            // 8f. Add to InMemoryVectorStore for immediate retrieval
            vectorStore.add(new VectorDocument(chunkText, sourceDocument.documentName(), embedding));
        }

        // ── Step 9: Mark READY ────────────────────────────────────────────────
        // Todo: Enable JPA auditing
        documentStatusService.updateDocumentStatus(sourceDocument.documentId(), String.valueOf(DocumentStatus.READY));

        System.out.println("\n" + "=".repeat(60));
        System.out.println("INGESTION COMPLETE: " + sourceDocument.documentName() + " v" + sourceDocument.version());
        System.out.println("New embeddings:    " + newEmbeddings);
        System.out.println("Reused embeddings: " + reusedEmbeddings);
        System.out.println("Vector store size: " + vectorStore.getDocumentCount());
        System.out.println("=".repeat(60) + "\n");

        return IngestionResult.success(
                sourceDocument.documentId(), sourceDocument.documentName(), sourceDocument.version(), sourceDocument.checkSum(),
                chunkTexts.size(), newEmbeddings, reusedEmbeddings);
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