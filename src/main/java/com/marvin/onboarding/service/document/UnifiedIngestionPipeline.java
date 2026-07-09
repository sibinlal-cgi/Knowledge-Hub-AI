package com.marvin.onboarding.service.document;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.entity.DocumentMetadata;
import com.marvin.onboarding.exception.CustomDocumentException;
import com.marvin.onboarding.model.DocumentStatus;
import com.marvin.onboarding.model.IngestionRequest;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.rag.chunking.ChunkingService;
import com.marvin.onboarding.rag.embedding.EmbeddingOrchestrator;
import com.marvin.onboarding.rag.model.VectorDocument;
import com.marvin.onboarding.rag.model.VectorDocumentEntity;
import com.marvin.onboarding.rag.vectorstore.InMemoryVectorStore;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.repository.DocumentMetadataRepository;
import com.marvin.onboarding.repository.VectorDocumentRepository;
import com.marvin.onboarding.util.ChecksumUtil;
import com.marvin.onboarding.util.FileParserUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * High-performance, source-agnostic document ingestion pipeline.
 * <p>
 * Implements clean architecture and SOLID principles. 
 * Resolves performance issues by isolating network/I/O and text extraction completely 
 * outside of database transactions, and integrates perfectly with the onboarding package models.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UnifiedIngestionPipeline {

    private final DocumentMetadataRepository metadataRepository;
    private final DocumentChunkRepository documentChunkRepository;
    private final VectorDocumentRepository vectorRepository;
    private final ChunkingService chunkingService;
    private final EmbeddingOrchestrator embeddingOrchestrator;
    private final DocumentStatusService documentStatusService;
    private final FileParserUtil fileParserUtil;
    private final ChecksumUtil checksumUtil;
    private final InMemoryVectorStore vectorStore;

    /**
     * Deletes a document, its chunks, and all its embeddings.
     * Reuses existing repositories and refreshes the RAM vector store automatically.
     *
     * @param documentName the original filename to delete
     */
    @Transactional(rollbackFor = Exception.class)
    public void deleteDocument(String documentName) {
        log.info("UnifiedIngestionPipeline - Request received to delete document: {}", documentName);
        Optional<DocumentMetadata> docOpt = metadataRepository.findLatestByDocumentName(documentName);
        if (docOpt.isPresent()) {
            DocumentMetadata doc = docOpt.get();
            UUID documentId = doc.getDocumentId();

            // 1. Delete associated embeddings
            vectorRepository.deleteByDocumentId(documentId.toString());

            // 2. Delete associated chunks
            documentChunkRepository.deleteByDocumentId(documentId);

            // 3. Delete metadata
            metadataRepository.delete(doc);

            // 4. Force reload memory vector store so the chatbot RAM is immediately cleared of deleted chunks
            vectorStore.clear();
            List<VectorDocumentEntity> entities = vectorRepository.findAllLatestVersions();
            for (VectorDocumentEntity entity : entities) {
                List<Double> embedding = deserializeEmbedding(entity.getEmbeddingJson());
                vectorStore.add(new VectorDocument(
                        entity.getChunkText(), entity.getSource(), embedding));
            }

            log.info("UnifiedIngestionPipeline - Successfully deleted document '{}' and all associated chunks/embeddings.", documentName);
        } else {
            log.info("UnifiedIngestionPipeline - Document '{}' not found for deletion. Skipping.", documentName);
        }
    }

    /**
     * Executes the source-agnostic ingestion flow.
     * Guaranteed to have ZERO network calls inside database transaction scopes.
     *
     * @param request the standardized ingestion request packet
     */
    public void ingest(IngestionRequest request) {
        String documentName = request.documentName();
        log.info("UnifiedIngestionPipeline - Commencing ingestion for document: {}", documentName);

        try {
            // 1. Read input stream to raw byte array (completely outside DB transactions)
            byte[] fileBytes;
            try (var input = request.contentStream()) {
                fileBytes = input.readAllBytes();
            }

            if (fileBytes.length == 0) {
                log.warn("UnifiedIngestionPipeline - Empty file payload received for document: {}", documentName);
                return;
            }

            // 2. Compute file checksum for duplicate prevention (outside DB transactions)
            String fileChecksum = checksumUtil.sha256(fileBytes);
            log.debug("UnifiedIngestionPipeline - SHA-256 checksum for {}: {}", documentName, fileChecksum);

            // 3. Early duplicate content detection (outside DB transactions)
            if (metadataRepository.existsByChecksum(fileChecksum)) {
                log.info("UnifiedIngestionPipeline - Same content already ingested (duplicate checksum {}). Skipping: {}", 
                        fileChecksum, documentName);
                return;
            }

            // 4. File text extraction (heavy CPU and potential I/O, done outside DB transactions)
            String content;
            try (var byteStream = new ByteArrayInputStream(fileBytes)) {
                content = fileParserUtil.extractText(byteStream, documentName);
            }

            if (content == null || content.isBlank()) {
                log.warn("UnifiedIngestionPipeline - No text extracted from document: {}. Skipping.", documentName);
                return;
            }

            // 5. Execute state changes, chunking, and embedding scheduling inside a tight database transaction
            UUID documentId = saveMetadataAndChunk(documentName, fileChecksum, (long) fileBytes.length, content);
            log.info("UnifiedIngestionPipeline - Successfully completed ingestion orchestration for: {} (id: {})", 
                    documentName, documentId);

        } catch (IOException e) {
            log.error("UnifiedIngestionPipeline - I/O error occurred processing document: {}", documentName, e);
            throw new CustomDocumentException("Unable to read document stream", e);
        } catch (Exception e) {
            log.error("UnifiedIngestionPipeline - Ingestion pipeline failure for: {}", documentName, e);
            throw new CustomDocumentException("Ingestion pipeline failure", e);
        }
    }

    /**
     * Isolated database transactional scope to initialize metadata, perform text chunking, 
     * schedule embedding generation, and transition document state.
     */
    @Transactional(rollbackFor = Exception.class)
    public UUID saveMetadataAndChunk(String documentName, String fileChecksum, long size, String content) {
        Optional<DocumentMetadata> existingDoc = metadataRepository.findLatestByDocumentName(documentName);
        UUID documentId;
        int version;
        DocumentMetadata metadata;

        if (existingDoc.isPresent()) {
            documentId = existingDoc.get().getDocumentId();
            version = existingDoc.get().getVersion() + 1;
            metadata = existingDoc.get();
            metadata.setVersion(version);
            metadata.setChecksum(fileChecksum);
            metadata.setFileSize(size);
            metadata.setStatus(DocumentStatus.PROCESSING);
            metadata.setUploadedAt(LocalDateTime.now());
            metadata.setCompletedAt(null);
        } else {
            documentId = UUID.randomUUID();
            version = 1;
            metadata = new DocumentMetadata(documentId, documentName, fileChecksum, version, size, UUID.randomUUID());
        }

        // Save immediately to ensure subsequent queries in ChunkingService can locate it
        metadataRepository.saveAndFlush(metadata);

        // Slice text into chunks using the configured core strategies
        SourceDocument sourceDoc = new SourceDocument(documentName, documentId, content, version, fileChecksum);
        List<DocumentChunk> chunks = chunkingService.chunkDocument(sourceDoc);
        log.info("UnifiedIngestionPipeline - Sliced '{}' into {} chunks", documentName, chunks.size());

        // Delegate downstream to generating embeddings asynchronously (non-blocking)
        embeddingOrchestrator.processEmbeddingsAsync(documentId, chunks);

        // Update document status to READY and save
        documentStatusService.updateDocumentStatus(documentId, DocumentStatus.READY);
        metadata.setStatus(DocumentStatus.READY);
        metadata.setCompletedAt(LocalDateTime.now());
        metadataRepository.save(metadata);

        return documentId;
    }

    // ── Helper Deserialization Methods ────────────────────────────────────────

    private List<Double> deserializeEmbedding(String json) {
        String[] parts = json.split(",");
        List<Double> result = new ArrayList<>(parts.length);
        for (String part : parts) {
            result.add(Double.parseDouble(part.trim()));
        }
        return result;
    }
}
