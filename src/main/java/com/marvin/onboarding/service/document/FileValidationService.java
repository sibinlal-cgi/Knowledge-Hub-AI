package com.marvin.onboarding.service.document;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class FileValidationService {

    protected void validateFile(MultipartFile file) {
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
}
