package com.marvin.onboarding.service.document;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.exception.CustomDocumentException;
import com.marvin.onboarding.model.DocumentStatus;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.rag.embedding.EmbeddingOrchestrator;
import com.marvin.onboarding.rag.chunking.ChunkingService;
import com.marvin.onboarding.repository.VectorDocumentRepository;
import com.marvin.onboarding.rag.vectorstore.InMemoryVectorStore;
import com.marvin.onboarding.rag.model.VectorDocument;
import com.marvin.onboarding.rag.model.VectorDocumentEntity;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Core document ingestion orchestrator updated for Visual RAG original image extraction and attachment mapping.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentIngestionOrchestrator {

    private final VectorDocumentRepository vectorRepository;
    private final ChunkingService chunkingService;
    private final InMemoryVectorStore vectorStore;
    private final DocumentUploadService documentUploadService;
    private final DocumentStatusService documentStatusService;
    private final EmbeddingOrchestrator embeddingOrchestrator;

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
            log.info("Loaded {} chunks into RAM. Chatbot ready!", entities.size());
        }
        log.info("=".repeat(60) + "\n");
    }

    public int reloadFromDB() {
        vectorStore.clear();
        List<VectorDocumentEntity> entities = vectorRepository.findAllLatestVersions();
        for (VectorDocumentEntity entity : entities) {
            List<Double> embedding = deserializeEmbedding(entity.getEmbeddingJson());
            vectorStore.add(new VectorDocument(
                    entity.getChunkText(), entity.getSource(), embedding));
        }
        log.info("Reloaded {} chunks from DB into RAM", vectorStore.getDocumentCount());
        return vectorStore.getDocumentCount();
    }

    public IngestionResult ingest(MultipartFile file) {
        UUID documentId = null;
        try {
            // Unified extraction point - extracts both text and images in one step
            DocumentUploadService.ProcessedUpload upload = documentUploadService.processDocumentWithImages(file);
            SourceDocument sourceDocument = upload.getSourceDocument();
            documentId = sourceDocument.documentId();

            // Slices document into chunks and maps associated images dynamically
            List<DocumentChunk> chunkTexts = chunkingService.chunkDocumentWithImages(sourceDocument, upload.getExtractedImages());
            log.info("------------------Created " + chunkTexts.size() + " chunks-----------");

            embeddingOrchestrator.processEmbeddingsAsync(documentId, chunkTexts);

            documentStatusService.updateDocumentStatus(documentId, DocumentStatus.READY);

            log.info("\n" + "=".repeat(60));
            log.info("INGESTION COMPLETE: " + sourceDocument.documentName() + " v" + sourceDocument.version());
            log.info("=".repeat(60) + "\n");

            return IngestionResult.success(
                    documentId, sourceDocument.documentName(), sourceDocument.version(), sourceDocument.checkSum(),
                    chunkTexts.size(), 1, 1);
        } catch (Exception ex) {
            log.error("Unable to proceed with document ingestion: ", ex);
            if (documentId != null) documentStatusService.updateDocumentStatus(documentId, DocumentStatus.FAILED);
            throw new CustomDocumentException("Unable to proceed with document ingestion: " + ex.getMessage(), ex);
        }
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
