package com.marvin.onboarding_backend.service.document;

import org.springframework.stereotype.Service;

import java.security.MessageDigest;

/**
 * Centralized checksum computation service.
 * Used for generating MD5 hashes for files and text chunks.
 */
@Service
public class ChecksumService {

    /**
     * Compute MD5 hex string of raw bytes.
     * Used for file-level checksum (byte[] from MultipartFile).
     *
     * @param bytes raw file bytes
     * @return 32-character lowercase hex string
     */
    public String md5(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(bytes);
            return bytesToHex(digest);
        } catch (Exception e) {
            throw new RuntimeException("MD5 computation failed", e);
        }
    }

    /**
     * Compute MD5 hex string of a String.
     * Used for chunk-level checksum.
     *
     * @param text the chunk text
     * @return 32-character lowercase hex string
     */
    public String md5(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(text.getBytes());
            return bytesToHex(digest);
        } catch (Exception e) {
            throw new RuntimeException("MD5 computation failed", e);
        }
    }

    /**
     * Convert raw bytes to lowercase hex string.
     * e.g. byte 255 → "ff", byte 10 → "0a"
     */
    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}