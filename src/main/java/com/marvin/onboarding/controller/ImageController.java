package com.marvin.onboarding.controller;

import com.marvin.onboarding.entity.DocumentImage;
import com.marvin.onboarding.repository.DocumentImageRepository;
import com.marvin.onboarding.service.document.ImageStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.UUID;

/**
 * Controller exposing secure endpoints to serve ingested physical images directly to the client.
 */
@RestController
@RequestMapping("/api/images")
@RequiredArgsConstructor
@Slf4j
public class ImageController {

    private final DocumentImageRepository documentImageRepository;
    private final ImageStorageService imageStorageService;

    /**
     * Retrieve and stream binary image payload.
     *
     * @param id the unique image UUID
     * @return binary array response stream with correct content type headers
     */
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> getImage(@PathVariable("id") UUID id) {
        log.info("Servicing visual asset request for image UUID: {}", id);

        return documentImageRepository.findById(id)
                .map(image -> {
                    try {
                        byte[] bytes = imageStorageService.retrieve(image.getStoragePath());
                        HttpHeaders headers = new HttpHeaders();
                        headers.setContentType(MediaType.parseMediaType(image.getMimeType()));
                        headers.setCacheControl("max-age=604800, must-revalidate"); // Cache for 7 days
                        
                        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
                    } catch (IOException e) {
                        log.error("Failed to retrieve raw image binary from physical storage", e);
                        return new ResponseEntity<byte[]>(HttpStatus.INTERNAL_SERVER_ERROR);
                    }
                })
                .orElseGet(() -> new ResponseEntity<>(HttpStatus.NOT_FOUND));
    }
}
