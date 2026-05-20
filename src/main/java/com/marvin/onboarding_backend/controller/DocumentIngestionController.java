package com.marvin.onboarding_backend.controller;

import com.marvin.onboarding_backend.model.DocumentMetadata;
import com.marvin.onboarding_backend.repository.DocumentMetadataRepository;
import com.marvin.onboarding_backend.service.document.DocumentIngestionService;
import com.marvin.onboarding_backend.service.document.IngestionException;
import com.marvin.onboarding_backend.service.document.IngestionResult;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

/**
 * REST controller for document ingestion.
 *
 * ENDPOINTS:
 * POST /api/documents/ingest         → upload and ingest a document
 * GET  /api/documents                → list all ingested documents
 * GET  /api/documents/{documentId}   → get one document's metadata
 *
 * All endpoints require ADMIN authentication.

 * URL:    http://localhost:8080/api/documents/ingest
 * */

@RestController
@RequestMapping("/api/documents")
public class DocumentIngestionController {

    private final DocumentIngestionService   ingestionService;
    private final DocumentMetadataRepository metadataRepository;

    public DocumentIngestionController(
            DocumentIngestionService ingestionService,
            DocumentMetadataRepository metadataRepository) {
        this.ingestionService   = ingestionService;
        this.metadataRepository = metadataRepository;
    }

    /**
     * Ingest a document via multipart file upload.
     *
     * WHAT MULTIPART MEANS:
     * HTTP request body is split into named "parts".
     * Each part has a name and binary content.
     * We read the part named "file" → Spring gives us MultipartFile.
     *
     * @RequestParam("file") reads a simple form field named "file".
     * Works the same as @RequestPart for file uploads.
     *
     * @param file the uploaded file
     * @return IngestionResult as JSON
     */
    @PostMapping(
            value    = "/ingest",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public ResponseEntity<?> ingestDocument(
            @RequestParam("file") MultipartFile file) {

        System.out.println("Ingest request: " + file.getOriginalFilename()
                + " (" + file.getSize() + " bytes)");

        try {
            IngestionResult result = ingestionService.ingest(file);
            return ResponseEntity.ok(result);

        } catch (IngestionException e) {
            // Validation failure → 400 Bad Request
            return ResponseEntity.badRequest()
                    .body(Map.of("error", e.getMessage()));

        } catch (Exception e) {
            // Unexpected error → 500 Internal Server Error
            System.out.println("Unexpected error: " + e.getMessage());
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Internal error: " + e.getMessage()));
        }
    }

    /**
     * List all ingested documents.
     */
    @GetMapping
    public ResponseEntity<List<DocumentMetadata>> listDocuments() {
        return ResponseEntity.ok(metadataRepository.findAll());
    }

    /**
     * Get metadata of one specific document by its UUID.
     */
    @GetMapping("/{documentId}")
    public ResponseEntity<?> getDocument(@PathVariable String documentId) {
        return metadataRepository.findByDocumentId(documentId)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}