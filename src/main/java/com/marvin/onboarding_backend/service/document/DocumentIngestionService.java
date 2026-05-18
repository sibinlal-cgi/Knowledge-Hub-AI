package com.marvin.onboarding_backend.service.document;

import com.marvin.onboarding_backend.model.DocumentChunk;
import com.marvin.onboarding_backend.model.DocumentMetadata;
import com.marvin.onboarding_backend.model.DocumentMetadata.DocumentStatus;
import com.marvin.onboarding_backend.rag.embedding.EmbeddingService;
import com.marvin.onboarding_backend.rag.ingestion.ChunkingService;
import com.marvin.onboarding_backend.rag.model.VectorDocument;
import com.marvin.onboarding_backend.rag.model.VectorDocumentEntity;
import com.marvin.onboarding_backend.rag.vectorstore.InMemoryVectorStore;
import com.marvin.onboarding_backend.repository.DocumentChunkRepository;
import com.marvin.onboarding_backend.repository.DocumentMetadataRepository;
import com.marvin.onboarding_backend.repository.VectorDocumentRepository;
import com.marvin.onboarding_backend.util.ChecksumUtil;
import com.marvin.onboarding_backend.util.FileParserUtil;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Core document ingestion service.
 *
 * RESPONSIBILITY: Orchestrates the full ingestion pipeline.
 * Delegates to:
 *   - FileParserUtil     → text extraction
 *   - ChecksumUtil       → SHA-256 checksums
 *   - ChunkingService    → chunking (reused, unchanged)
 *   - EmbeddingService   → embedding generation
 *   - InMemoryVectorStore→ RAM storage for fast retrieval
 *
 * FLOW:
 * 1.  Validate file
 * 2.  Extract text
 * 3.  Generate file checksum (SHA-256)
 * 4.  Duplicate document check → reject if same checksum exists
 * 5.  Create document version (new or increment)
 * 6.  Save DocumentMetadata (status: PROCESSING)
 * 7.  Chunk text using ChunkingService
 * 8.  For each chunk:
 *     a. Generate chunk checksum (SHA-256)
 *     b. Check duplicate chunk → reuse embedding if exists
 *     c. Save to document_chunks
 *     d. Generate embedding (only if new chunk)
 *     e. Save to vector_documents
 *     f. Add to InMemoryVectorStore
 * 9.  Mark DocumentMetadata as READY
 * 10. Return IngestionResult
 */
@Service
public class DocumentIngestionService {

    private final DocumentMetadataRepository metadataRepository;
    private final DocumentChunkRepository    chunkRepository;
    private final VectorDocumentRepository   vectorRepository;
    private final ChunkingService            chunkingService;
    private final EmbeddingService           embeddingService;
    private final ChecksumUtil               checksumUtil;
    private final FileParserUtil             fileParserUtil;
    private final InMemoryVectorStore        vectorStore;

    public DocumentIngestionService(
            DocumentMetadataRepository metadataRepository,
            DocumentChunkRepository chunkRepository,
            VectorDocumentRepository vectorRepository,
            ChunkingService chunkingService,
            EmbeddingService embeddingService,
            ChecksumUtil checksumUtil,
            FileParserUtil fileParserUtil,
            InMemoryVectorStore vectorStore) {

        this.metadataRepository = metadataRepository;
        this.chunkRepository    = chunkRepository;
        this.vectorRepository   = vectorRepository;
        this.chunkingService    = chunkingService;
        this.embeddingService   = embeddingService;
        this.checksumUtil       = checksumUtil;
        this.fileParserUtil     = fileParserUtil;
        this.vectorStore        = vectorStore;
    }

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

        System.out.println("\nIngestion started: " + file.getOriginalFilename());

        // ── Step 1: Validate ─────────────────────────────────────────────────
        validateFile(file);

        // ── Step 2: Extract text ─────────────────────────────────────────────
        String content;
        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
            content   = fileParserUtil.extractText(file);
        } catch (IOException e) {
            throw new IngestionException("Failed to read file: " + e.getMessage());
        }

        if (content == null || content.isBlank()) {
            throw new IngestionException("Document is empty: "
                    + file.getOriginalFilename());
        }

        // ── Step 3: Generate file checksum (SHA-256) ─────────────────────────
        String fileChecksum = checksumUtil.sha256(fileBytes);
        System.out.println("SHA-256 checksum: " + fileChecksum);

        // ── Step 4: Duplicate document detection ─────────────────────────────
        if (metadataRepository.existsByChecksum(fileChecksum)) {
            DocumentMetadata existing = metadataRepository
                    .findByChecksum(fileChecksum).orElseThrow();
            System.out.println("Duplicate document — same content already ingested");
            return IngestionResult.duplicate(
                    existing.getDocumentId(),
                    existing.getDocumentName(),
                    existing.getVersion(),
                    fileChecksum);
        }

        // ── Step 5: Create document version ──────────────────────────────────
        String documentName = file.getOriginalFilename();
        Optional<DocumentMetadata> existingDoc =
                metadataRepository.findLatestByDocumentName(documentName);

        String documentId;
        int version;

        if (existingDoc.isPresent()) {
            // Same filename, different content → increment version
            documentId = existingDoc.get().getDocumentId();
            version    = existingDoc.get().getVersion() + 1;
            System.out.println("New version: " + documentName + " v" + version);
        } else {
            // Brand new document
            documentId = UUID.randomUUID().toString();
            version    = 1;
            System.out.println("New document: " + documentName);
        }

        // ── Step 6: Save DocumentMetadata (PROCESSING) ───────────────────────
        // ── Step 6: Save DocumentMetadata ────────────────────
        DocumentMetadata metadata;

        if (existingDoc.isPresent()) {

            metadata = existingDoc.get();
            metadata.setVersion(version);
            metadata.setChecksum(fileChecksum);
            metadata.setFileSize(file.getSize());
            metadata.setStatus(DocumentStatus.PROCESSING);
            metadata.setUploadedAt(LocalDateTime.now());
            metadata.setCompletedAt(null);
        } else {
            metadata = new DocumentMetadata(
                    documentId, documentName, fileChecksum, version, file.getSize());
        }
        metadataRepository.save(metadata);

        // ── Step 7: Chunk the document ───────────────────────────────────────
        // Reusing existing ChunkingService — unchanged as requested
        List<String> chunkTexts = chunkingService.chunkDocument(content);
        System.out.println("Created " + chunkTexts.size() + " chunks");

        int newEmbeddings    = 0;
        int reusedEmbeddings = 0;

        // ── Step 8: Process each chunk ───────────────────────────────────────
        for (int i = 0; i < chunkTexts.size(); i++) {
            String chunkText     = chunkTexts.get(i);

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
                    documentId, version, i, chunkText, chunkChecksum);
            chunkRepository.save(chunk);

            // 8e. Save embedding to vector_documents table
            String embeddingJson = serializeEmbedding(embedding);
            VectorDocumentEntity vectorEntity = new VectorDocumentEntity(
                    documentId, chunk.getId(), version,
                    documentName, chunkText, embeddingJson, chunkChecksum);
            vectorRepository.save(vectorEntity);

            // 8f. Add to InMemoryVectorStore for immediate retrieval
            vectorStore.add(new VectorDocument(chunkText, documentName, embedding));
        }

        // ── Step 9: Mark READY ────────────────────────────────────────────────
        metadata.setStatus(DocumentStatus.READY);
        metadata.setCompletedAt(LocalDateTime.now());
        metadataRepository.save(metadata);

        System.out.println("\n" + "=".repeat(60));
        System.out.println("INGESTION COMPLETE: " + documentName + " v" + version);
        System.out.println("New embeddings:    " + newEmbeddings);
        System.out.println("Reused embeddings: " + reusedEmbeddings);
        System.out.println("Vector store size: " + vectorStore.getDocumentCount());
        System.out.println("=".repeat(60) + "\n");

        return IngestionResult.success(
                documentId, documentName, version, fileChecksum,
                chunkTexts.size(), newEmbeddings, reusedEmbeddings);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty())
            throw new IngestionException("File is empty");

        String filename = file.getOriginalFilename();
        if (filename == null || filename.isBlank())
            throw new IngestionException("Filename is missing");

        String lower = filename.toLowerCase();
        if (!lower.endsWith(".docx") && !lower.endsWith(".txt")
                && !lower.endsWith(".md") && !lower.endsWith(".pdf"))
            throw new IngestionException(
                    "Unsupported file type. Supported: .docx, .pdf, .txt, .md");

        if (file.getSize() > 20L * 1024 * 1024)
            throw new IngestionException("File too large. Max size: 20MB");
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