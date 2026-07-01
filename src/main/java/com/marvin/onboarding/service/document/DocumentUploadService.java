package com.marvin.onboarding.service.document;

import com.marvin.onboarding.exception.CustomDocumentException;
import com.marvin.onboarding.entity.DocumentMetadata;
import com.marvin.onboarding.model.DocumentStatus;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.repository.DocumentMetadataRepository;
import com.marvin.onboarding.util.ChecksumUtil;
import com.marvin.onboarding.util.FileParserUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class DocumentUploadService {

    private final DocumentMetadataRepository metadataRepository;
    private final ChecksumUtil checksumUtil;
    private final FileParserUtil fileParserUtil;
    private final FileValidationService fileValidationService;

    @Transactional(rollbackFor = Exception.class)
    public SourceDocument processDocument(MultipartFile file) {

        fileValidationService.validateFile(file);

        // ── Step 2: Extract text ─────────────────────────────────────────────
        String content;
        byte[] fileBytes;
        try {
            fileBytes = file.getBytes();
            content = fileParserUtil.extractText(file);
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
            throw new CustomDocumentException("Document is already present with same content.");
        }

        // ── Step 5: Create document version ──────────────────────────────────
        String documentName = file.getOriginalFilename();
        Optional<DocumentMetadata> existingDoc =
                metadataRepository.findLatestByDocumentName(documentName);

        UUID documentId;
        int version;

        if (existingDoc.isPresent()) {
            // Same filename, different content → increment version
            documentId = existingDoc.get().getDocumentId();
            version = existingDoc.get().getVersion() + 1;
            System.out.println("New version: " + documentName + " v" + version);
        } else {
            // Brand new document
            documentId = UUID.randomUUID();
            version = 1;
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
                    documentId, documentName, fileChecksum, version, file.getSize(), UUID.randomUUID());
        }
        metadataRepository.save(metadata);
        return new SourceDocument(documentName, documentId, content, version, fileChecksum);
    }

}
