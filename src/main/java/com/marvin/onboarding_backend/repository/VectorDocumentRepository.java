package com.marvin.onboarding_backend.repository;

import com.marvin.onboarding_backend.rag.model.VectorDocumentEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface VectorDocumentRepository extends JpaRepository<VectorDocumentEntity, Long> {

    // Load all chunks for a given source file
    List<VectorDocumentEntity> findBySource(String source);

    // Check if a file has already been embedded
    boolean existsBySource(String source);

    // Delete all chunks for a file (used when re-ingesting updated files)
    void deleteBySource(String source);
}