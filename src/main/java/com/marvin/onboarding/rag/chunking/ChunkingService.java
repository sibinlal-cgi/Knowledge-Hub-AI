package com.marvin.onboarding.rag.chunking;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.entity.DocumentMetadata;
import com.marvin.onboarding.enums.ChunkingType;
import com.marvin.onboarding.exception.CustomDocumentException;
import com.marvin.onboarding.model.ExtractedImage;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.rag.model.TextChunk;
import com.marvin.onboarding.rag.service.ChunkPersistenceService;
import com.marvin.onboarding.repository.DocumentMetadataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ChunkingService {

    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final ChunkPersistenceService chunkPersistenceService;

    @Transactional(rollbackFor = Exception.class)
    public List<DocumentChunk> chunkDocumentWithImages(SourceDocument document, List<ExtractedImage> extractedImages) {
        Optional<DocumentMetadata> documentEntity = documentMetadataRepository.findByDocumentId(document.documentId());
        if (documentEntity.isEmpty()) throw new CustomDocumentException("Could not find the document");
        
        IChunkingStrategy strategy = chunkingStrategyFactory.getChunkingStrategy(ChunkingType.ONBOARDING);
        List<TextChunk> documentChunks = strategy.getChunks(document);
        return chunkPersistenceService.saveChunksWithImages(
                document.documentId(), document.documentName(), documentChunks, extractedImages);
    }

    @Transactional(rollbackFor = Exception.class)
    public List<DocumentChunk> chunkDocument(SourceDocument document) {
        return chunkDocumentWithImages(document, Collections.emptyList());
    }
}
