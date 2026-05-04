package com.marvin.onboarding_backend.service;

import com.marvin.onboarding_backend.rag.model.VectorDocument;
import com.marvin.onboarding_backend.rag.model.VectorDocumentEntity;
import com.marvin.onboarding_backend.repository.VectorDocumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Handles saving and loading embeddings to/from PostgreSQL.
 *
 * KEY FIX: saveChunk now accepts fileHash (MD5 of the FULL file content),
 * not the chunk text hash. This ensures hasContentChanged works correctly —
 * all chunks of the same file share the same hash, so comparison is accurate.
 */
@Service
public class EmbeddingPersistenceService {

    private final VectorDocumentRepository vectorDocumentRepository;

    public EmbeddingPersistenceService(VectorDocumentRepository vectorDocumentRepository) {
        this.vectorDocumentRepository = vectorDocumentRepository;
    }

    public boolean hasEmbeddingsForSource(String source) {
        return vectorDocumentRepository.existsBySource(source);
    }

    public List<VectorDocument> loadFromDB(String source) {
        List<VectorDocumentEntity> entities = vectorDocumentRepository.findBySource(source);
        List<VectorDocument> docs = new ArrayList<>();
        for (VectorDocumentEntity entity : entities) {
            List<Double> embedding = deserializeEmbedding(entity.getEmbeddingJson());
            docs.add(new VectorDocument(entity.getChunkText(), entity.getSource(), embedding));
        }
        System.out.println("📂 Loaded " + docs.size() + " chunks from DB for: " + source);
        return docs;
    }

    public List<VectorDocument> loadAllFromDB() {
        List<VectorDocumentEntity> entities = vectorDocumentRepository.findAll();
        List<VectorDocument> docs = new ArrayList<>();
        for (VectorDocumentEntity entity : entities) {
            List<Double> embedding = deserializeEmbedding(entity.getEmbeddingJson());
            docs.add(new VectorDocument(entity.getChunkText(), entity.getSource(), embedding));
        }
        System.out.println("📦 Loaded total " + docs.size() + " chunks from DB");
        return docs;
    }

    /**
     * Save a chunk to DB.
     * @param fileHash  MD5 of the FULL file content — NOT the chunk text.
     *                  All chunks of the same file must share this same hash.
     */
    @Transactional
    public void saveChunk(String source, String chunkText, List<Double> embedding, String fileHash) {
        String embeddingJson = serializeEmbedding(embedding);
        VectorDocumentEntity entity = new VectorDocumentEntity(source, chunkText, embeddingJson, fileHash);
        vectorDocumentRepository.save(entity);
    }

    @Transactional
    public void deleteEmbeddingsForSource(String source) {
        vectorDocumentRepository.deleteBySource(source);
        System.out.println("🗑️  Deleted existing embeddings for: " + source);
    }

    /**
     * Returns true if the file content has changed since it was last embedded.
     * Compares MD5 of current full file content against the stored hash.
     * Since all chunks store the same file-level hash, we just check the first chunk.
     */
    public boolean hasContentChanged(String source, String currentContent) {
        List<VectorDocumentEntity> existing = vectorDocumentRepository.findBySource(source);
        if (existing.isEmpty()) return true;

        String currentHash = md5Hash(currentContent);
        String storedHash = existing.get(0).getContentHash();

        boolean changed = !storedHash.equals(currentHash);
        if (changed) {
            System.out.println("   🔍 Content hash changed — will re-embed.");
        }
        return changed;
    }

    /**
     * Public helper for DocumentIngestionService to compute file hash.
     */
    public String computeFileHash(String content) {
        return md5Hash(content);
    }

    // ==================== PRIVATE HELPERS ====================

    private String serializeEmbedding(List<Double> embedding) {
        return embedding.stream()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    private List<Double> deserializeEmbedding(String embeddingJson) {
        String[] parts = embeddingJson.split(",");
        List<Double> result = new ArrayList<>(parts.length);
        for (String part : parts) {
            result.add(Double.parseDouble(part.trim()));
        }
        return result;
    }

    private String md5Hash(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(text.getBytes());
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(text.hashCode());
        }
    }
}