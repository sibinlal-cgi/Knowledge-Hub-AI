package com.marvin.onboarding_backend.service.document;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Extracts plain text from uploaded document files.
 *
 * Supports: .docx, .txt, .md, .pdf
 */
@Service
public class DocumentTextExtractorService {

    /**
     * Extract plain text from a MultipartFile.
     */
    public String extract(MultipartFile file) throws IOException {

        String filename = file.getOriginalFilename();

        if (filename == null) {
            throw new IllegalArgumentException("Filename is null");
        }

        String lower = filename.toLowerCase();

        if (lower.endsWith(".docx")) {
            return extractDocx(file.getInputStream());

        } else if (lower.endsWith(".pdf")) {
            return extractPdf(file.getInputStream());

        } else if (lower.endsWith(".txt") || lower.endsWith(".md")) {
            return extractText(file.getBytes());

        } else {
            throw new IllegalArgumentException(
                    "Unsupported file type: " + filename +
                            ". Supported: .pdf, .docx, .txt, .md");
        }
    }

    // ── DOCX extractor ───────────────────────────────────────────────────────

    private String extractDocx(InputStream inputStream) throws IOException {

        try (XWPFDocument doc = new XWPFDocument(inputStream);
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {

            String text = extractor.getText();

            if (text == null || text.isBlank()) {
                throw new IOException("Document appears to be empty");
            }

            return text;
        }
    }

    // ── PDF extractor (FIXED for PDFBox 3.x) ────────────────────────────────

    private String extractPdf(InputStream inputStream) throws IOException {

        byte[] bytes = inputStream.readAllBytes();

        try (PDDocument document = Loader.loadPDF(bytes)) {

            PDFTextStripper stripper = new PDFTextStripper();

            String text = stripper.getText(document);

            if (text == null || text.isBlank()) {
                throw new IOException("PDF appears to be empty or scanned");
            }

            return text;
        }
    }

    // ── TXT / MD extractor ───────────────────────────────────────────────────

    private String extractText(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}