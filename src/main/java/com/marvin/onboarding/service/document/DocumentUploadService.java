package com.marvin.onboarding.service.document;

import com.marvin.onboarding.exception.CustomDocumentException;
import com.marvin.onboarding.entity.DocumentMetadata;
import com.marvin.onboarding.model.DocumentStatus;
import com.marvin.onboarding.model.ExtractedImage;
import com.marvin.onboarding.model.ParsedDocument;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.repository.DocumentMetadataRepository;
import com.marvin.onboarding.util.ChecksumUtil;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentUploadService {

    private final DocumentMetadataRepository metadataRepository;
    private final ChecksumUtil checksumUtil;
    private final ImageExtractionParserService imageExtractionParserService;
    private final FileValidationService fileValidationService;

    @Getter
    public static class ProcessedUpload {
        private final SourceDocument sourceDocument;
        private final List<ExtractedImage> extractedImages;

        public ProcessedUpload(SourceDocument sourceDocument, List<ExtractedImage> extractedImages) {
            this.sourceDocument = sourceDocument;
            this.extractedImages = extractedImages;
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public ProcessedUpload processDocumentWithImages(MultipartFile file) {
        fileValidationService.validateFile(file);

        // ── Step 2: Extract text and images inside a single unified parsing step ──────────────────
        ParsedDocument parsedDocument;
        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
            parsedDocument = imageExtractionParserService.parse(file.getInputStream(), file.getOriginalFilename());
        } catch (IOException e) {
            throw new IngestionException("Failed to parse document: " + e.getMessage());
        }

        String content = parsedDocument.getPlainText();
        if (content == null || content.isBlank()) {
            throw new IngestionException("Document is empty: " + file.getOriginalFilename());
        }

        // ── Step 3: Generate file checksum (SHA-256) ─────────────────────────
        String fileChecksum = checksumUtil.sha256(fileBytes);
        log.info("SHA-256 checksum: {}", fileChecksum);

        // ── Step 4: Duplicate document detection ─────────────────────────────
        if (metadataRepository.existsByChecksum(fileChecksum)) {
            throw new CustomDocumentException("Document is already present with same content.");
        }

        // ── Step 5: Create document version ──────────────────────────────────
        String documentName = file.getOriginalFilename();
        Optional<DocumentMetadata> existingDoc = metadataRepository.findLatestByDocumentName(documentName);

        UUID documentId;
        int version;

        if (existingDoc.isPresent()) {
            documentId = existingDoc.get().getDocumentId();
            version = existingDoc.get().getVersion() + 1;
            log.info("New version: {} v{}", documentName, version);
        } else {
            documentId = UUID.randomUUID();
            version = 1;
            log.info("New document: {}", documentName);
        }

        // ── Step 6: Save DocumentMetadata (PROCESSING) ───────────────────────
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
                    documentId, documentName, fileChecksum, version, file.getSize(), UUID.randomUUID());
        }
        metadataRepository.save(metadata);

        SourceDocument sourceDoc = new SourceDocument(documentName, documentId, content, version, fileChecksum);
        return new ProcessedUpload(sourceDoc, parsedDocument.getImages());
    }

    // Deprecated legacy method preserved for backward compatibility
    @Transactional(rollbackFor = Exception.class)
    public SourceDocument processDocument(MultipartFile file) {
        return processDocumentWithImages(file).getSourceDocument();
    }
}
