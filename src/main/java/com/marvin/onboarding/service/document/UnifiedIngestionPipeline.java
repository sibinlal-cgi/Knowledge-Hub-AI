package com.marvin.onboarding.service.document;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.entity.DocumentMetadata;
import com.marvin.onboarding.exception.CustomDocumentException;
import com.marvin.onboarding.model.DocumentStatus;
import com.marvin.onboarding.model.IngestionRequest;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.model.ParsedDocument;
import com.marvin.onboarding.rag.chunking.ChunkingService;
import com.marvin.onboarding.rag.embedding.EmbeddingOrchestrator;
import com.marvin.onboarding.rag.model.VectorDocument;
import com.marvin.onboarding.rag.model.VectorDocumentEntity;
import com.marvin.onboarding.rag.vectorstore.InMemoryVectorStore;
import com.marvin.onboarding.repository.DocumentChunkRepository;
import com.marvin.onboarding.repository.DocumentMetadataRepository;
import com.marvin.onboarding.repository.VectorDocumentRepository;
import com.marvin.onboarding.repository.DocumentImageRepository;
import com.marvin.onboarding.repository.DocumentChunkImageRepository;
import com.marvin.onboarding.util.ChecksumUtil;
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

/**
 * Source-agnostic document ingestion pipeline updated to extract original visual assets 
 * and establish relation mappings for automated external connectors (like SharePoint).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UnifiedIngestionPipeline {

    private final DocumentMetadataRepository metadataRepository;
    private final DocumentChunkRepository documentChunkRepository;
    private final VectorDocumentRepository vectorRepository;
    private final DocumentImageRepository documentImageRepository;
    private final DocumentChunkImageRepository documentChunkImageRepository;
    private final ChunkingService chunkingService;
    private final EmbeddingOrchestrator embeddingOrchestrator;
    private final DocumentStatusService documentStatusService;
    private final ImageExtractionParserService imageExtractionParserService;
    private final ChecksumUtil checksumUtil;
    private final InMemoryVectorStore vectorStore;

    @Transactional(rollbackFor = Exception.class)
    public void deleteDocument(String documentName) {
        log.info("UnifiedIngestionPipeline - Request received to delete document: {}", documentName);
        Optional<DocumentMetadata> docOpt = metadataRepository.findLatestByDocumentName(documentName);
        if (docOpt.isPresent()) {
            DocumentMetadata doc = docOpt.get();
            UUID documentId = doc.getDocumentId();

            // Delete associated embeddings
            vectorRepository.deleteByDocumentId(documentId.toString());
            
            // Delete associated mappings and images before deleting chunks and metadata
            documentChunkImageRepository.deleteByDocumentId(documentId);
            documentImageRepository.deleteByDocumentId(documentId);
            
            // Delete associated chunks
            documentChunkRepository.deleteByDocumentId(documentId);
            
            // Delete metadata
            metadataRepository.delete(doc);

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

    @Transactional(rollbackFor = Exception.class)
    public void ingest(IngestionRequest request) {
        String documentName = request.documentName();
        log.info("UnifiedIngestionPipeline - Commencing ingestion for document: {}", documentName);

        try {
            byte[] fileBytes;
            try (var input = request.contentStream()) {
                fileBytes = input.readAllBytes();
            }

            if (fileBytes.length == 0) {
                log.warn("UnifiedIngestionPipeline - Empty file payload received for document: {}", documentName);
                return;
            }

            String fileChecksum = checksumUtil.sha256(fileBytes);
            log.debug("UnifiedIngestionPipeline - SHA-256 checksum for {}: {}", documentName, fileChecksum);

            if (metadataRepository.existsByChecksum(fileChecksum)) {
                log.info("UnifiedIngestionPipeline - Same content already ingested (duplicate checksum {}). Skipping: {}", 
                        fileChecksum, documentName);
                return;
            }

            // Extract plain text and original images inside a single unified parsing step
            ParsedDocument parsedDocument;
            try (var byteStream = new ByteArrayInputStream(fileBytes)) {
                parsedDocument = imageExtractionParserService.parse(byteStream, documentName);
            }

            String content = parsedDocument.getPlainText();
            if (content == null || content.isBlank()) {
                log.warn("UnifiedIngestionPipeline - No text extracted from document: {}. Skipping.", documentName);
                return;
            }

            // Save metadata, text chunks, images, and relation maps transactionally
            UUID documentId = saveMetadataAndChunkWithImages(
                    documentName, fileChecksum, (long) fileBytes.length, content, parsedDocument.getImages());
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

    @Transactional(rollbackFor = Exception.class)
    public UUID saveMetadataAndChunkWithImages(
            String documentName, String fileChecksum, long size, String content, List<com.marvin.onboarding.model.ExtractedImage> images) {
        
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
            
            // Clean up old relations and image records to prepare for fresh extraction mapping
            documentChunkImageRepository.deleteByDocumentId(documentId);
            documentImageRepository.deleteByDocumentId(documentId);
            documentChunkRepository.deleteByDocumentId(documentId);
        } else {
            documentId = UUID.randomUUID();
            version = 1;
            metadata = new DocumentMetadata(documentId, documentName, fileChecksum, version, size, UUID.randomUUID());
        }

        metadataRepository.saveAndFlush(metadata);

        SourceDocument sourceDoc = new SourceDocument(documentName, documentId, content, version, fileChecksum);
        
        // Slices document into chunks and maps associated images dynamically
        List<DocumentChunk> chunks = chunkingService.chunkDocumentWithImages(sourceDoc, images);
        log.info("UnifiedIngestionPipeline - Sliced '{}' into {} chunks", documentName, chunks.size());

        embeddingOrchestrator.processEmbeddingsAsync(documentId, chunks);

        documentStatusService.updateDocumentStatus(documentId, DocumentStatus.READY);
        metadata.setStatus(DocumentStatus.READY);
        metadata.setCompletedAt(LocalDateTime.now());
        metadataRepository.save(metadata);

        return documentId;
    }

    // Deprecated legacy signature preserved for backward compatibility
    @Transactional(rollbackFor = Exception.class)
    public UUID saveMetadataAndChunk(String documentName, String fileChecksum, long size, String content) {
        return saveMetadataAndChunkWithImages(documentName, fileChecksum, size, content, List.of());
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
