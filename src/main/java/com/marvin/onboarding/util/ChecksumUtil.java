package com.marvin.onboarding.util;

import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;

/**
 * Utility for generating SHA-256 checksums.
 *
 * WHY SHA-256 OVER MD5:
 * - MD5 can have collisions (two different files same hash)
 * - SHA-256 is collision-resistant — used in production systems
 * - Your lead specifically mentioned SHA-256 for checksums
 *
 * Used for:
 * - File-level checksum → detect duplicate uploads
 * - Chunk-level checksum → detect duplicate chunks
 */
@Component
public class ChecksumUtil {

    /**
     * Generate SHA-256 hex string from raw bytes.
     * Used for file-level duplicate detection.
     *
     * Example:
     * bytes of "HR_Policy.docx" → "a3f5c9b2d8e1..."  (64 hex chars)
     *
     * Same file bytes ALWAYS produce same checksum.
     * Even one byte different → completely different checksum.
     */
    public String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            return bytesToHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 computation failed", e);
        }
    }

    /**
     * Generate SHA-256 hex string from a String.
     * Used for chunk-level duplicate detection.
     *
     * Example:
     * "Leave policy is 20 days..." → "7f83b1657..."  (64 hex chars)
     */
    public String sha256(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(text.getBytes());
            return bytesToHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("SHA-256 computation failed", e);
        }
    }

    /**
     * Convert raw bytes to lowercase hex string.
     * byte 255 → "ff"
     * byte 10  → "0a"
     */
    private String bytesToHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public static String calculateCheckSum(String content) {
        return DigestUtils.sha256Hex(content);
    }
}