package com.marvin.onboarding.util;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Utility for extracting plain text from uploaded document files.
 *
 * Supported formats:
 * - .docx  → Apache POI
 * - .pdf   → Apache PDFBox 3.x (uses Loader.loadPDF(byte[]) NOT PDDocument.load())
 * - .txt   → direct read
 * - .md    → direct read
 * */

@Component
public class FileParserUtil {

    /**
     * Extract plain text from any supported file type.
     *
     * @param file the uploaded MultipartFile
     * @return extracted plain text
     * @throws IOException if extraction fails
     * @throws IllegalArgumentException if file type not supported
     */
    public String extractText(MultipartFile file) throws IOException {
        String filename = file.getOriginalFilename();

        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Filename is missing");
        }

        String lower = filename.toLowerCase();

        if (lower.endsWith(".docx")) {
            return extractDocx(file.getInputStream());
        } else if (lower.endsWith(".pdf")) {
            return extractPdf(file.getBytes());  // ← must use bytes for PDFBox 3.x
        } else if (lower.endsWith(".txt") || lower.endsWith(".md")) {
            return extractText(file.getBytes());
        } else {
            throw new IllegalArgumentException(
                    "Unsupported file type: " + filename +
                            ". Supported: .docx, .pdf, .txt, .md");
        }
    }

    /**
     * Extract plain text from any supported file type via an InputStream.
     *
     * @param inputStream the source file stream
     * @param filename the original filename
     * @return extracted plain text
     * @throws IOException if extraction fails
     */
    public String extractText(InputStream inputStream, String filename) throws IOException {
        if (filename == null || filename.isBlank()) {
            throw new IllegalArgumentException("Filename is missing");
        }

        String lower = filename.toLowerCase();

        if (lower.endsWith(".docx")) {
            return extractDocx(inputStream);
        } else if (lower.endsWith(".pdf")) {
            byte[] bytes = inputStream.readAllBytes();
            return extractPdf(bytes);
        } else if (lower.endsWith(".txt") || lower.endsWith(".md")) {
            byte[] bytes = inputStream.readAllBytes();
            return extractText(bytes);
        } else {
            throw new IllegalArgumentException(
                    "Unsupported file type: " + filename +
                            ". Supported: .docx, .pdf, .txt, .md");
        }
    }

    // ── Private extractors ────────────────────────────────────────────────────

    /**
     * Extract text from .docx using Apache POI.
     * XWPFDocument reads the ZIP-based docx format.
     * XWPFWordExtractor pulls plain text from it.
     */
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

    /**
     * Extract text from .pdf using Apache PDFBox 3.x.
     *
     * WHY byte[] NOT InputStream:
     * PDFBox 3.x removed PDDocument.load(InputStream).
     * Now requires Loader.loadPDF(byte[]) or Loader.loadPDF(File).
     * We use byte[] since we already have it from MultipartFile.getBytes().
     */
    private String extractPdf(byte[] bytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            String text = stripper.getText(document);
            if (text == null || text.isBlank()) {
                throw new IOException(
                        "PDF appears to be empty or is a scanned image (no extractable text)");
            }
            return text;
        }
    }

    /**
     * Extract text from .txt or .md — just read bytes as UTF-8 string.
     */
    private String extractText(byte[] bytes) {
        return new String(bytes, StandardCharsets.UTF_8);
    }
}