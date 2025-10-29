package com.marvin.onboarding_backend.service;

import jakarta.annotation.PostConstruct;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

@Service
public class DocumentService {
    private final StringBuilder extractedText = new StringBuilder();

    @PostConstruct
    public void init() throws IOException {
        Resource folder = new ClassPathResource("onboarding");
        File folderFile = folder.getFile(); // throws IOException if not found

        try (Stream<Path> files = Files.walk(folderFile.toPath())) {
            files.filter(Files::isRegularFile).forEach(file -> {
                try (InputStream inputStream = Files.newInputStream(file)) {
                    String content = extractTextFromStream(inputStream, file.getFileName().toString());
                    extractedText.append(content).append("\n\n");
                 //   System.out.println("Extracted onboarding text:\n" + extractedText);
                } catch (IOException e) {
                    System.err.println("Failed to read file: " + file + " - " + e.getMessage());
                }
            });
        }
    }

    private String extractTextFromStream(InputStream inputStream, String filename) throws IOException {
        if (filename.endsWith(".pdf")) {
            try (PDDocument document = PDDocument.load(inputStream)) {
                return new PDFTextStripper().getText(document);
            }
        } else if (filename.endsWith(".doc") || filename.endsWith(".docx")) {
            try (XWPFDocument doc = new XWPFDocument(inputStream)) {
                return new XWPFWordExtractor(doc).getText();
            }
        } else if (filename.endsWith(".txt")) {
            return new String(inputStream.readAllBytes(), StandardCharsets.UTF_8);
        } else {
            return ""; // unsupported file type
        }
    }

    public String getExtractedText() {
        return extractedText.toString();
    }
}
