package com.marvin.onboarding.service.document;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * Enterprise filesystem-based implementation of {@link ImageStorageService}.
 * Externalizes file storage to application properties.
 */
@Service
public class FilesystemImageStorageService implements ImageStorageService {

    private final Path storageDirectory;

    public FilesystemImageStorageService(
            @Value("${marvin.images.storage-path:uploads/images}") String storagePath) {
        this.storageDirectory = Paths.get(storagePath).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.storageDirectory);
        } catch (IOException e) {
            throw new IngestionException("Failed to initialize physical image storage directory at " + storagePath, e);
        }
    }

    @Override
    public String store(UUID imageId, byte[] content, String mimeType) throws IOException {
        String extension = getExtensionFromMimeType(mimeType);
        String filename = imageId.toString() + extension;
        Path targetPath = this.storageDirectory.resolve(filename);

        Files.write(targetPath, content);
        // Return an abstract URI representing local storage
        return "local://" + filename;
    }

    @Override
    public byte[] retrieve(String storagePath) throws IOException {
        String filename = extractFilename(storagePath);
        Path targetPath = this.storageDirectory.resolve(filename);

        if (!Files.exists(targetPath)) {
            throw new IOException("Image file not found: " + filename);
        }
        return Files.readAllBytes(targetPath);
    }

    @Override
    public void delete(String storagePath) throws IOException {
        String filename = extractFilename(storagePath);
        Path targetPath = this.storageDirectory.resolve(filename);
        Files.deleteIfExists(targetPath);
    }

    private String getExtensionFromMimeType(String mimeType) {
        if (mimeType == null) return ".png";
        return switch (mimeType.toLowerCase()) {
            case "image/jpeg", "image/jpg" -> ".jpg";
            case "image/gif" -> ".gif";
            case "image/webp" -> ".webp";
            default -> ".png";
        };
    }

    private String extractFilename(String storagePath) {
        if (storagePath.startsWith("local://")) {
            return storagePath.substring(8);
        }
        return storagePath;
    }
}
