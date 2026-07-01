package com.marvin.onboarding.rag.chunking;

import com.marvin.onboarding.entity.DocumentChunk;
import com.marvin.onboarding.entity.DocumentMetadata;
import com.marvin.onboarding.enums.ChunkingType;
import com.marvin.onboarding.exception.CustomDocumentException;
import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.rag.model.TextChunk;
import com.marvin.onboarding.rag.service.ChunkPersistenceService;
import com.marvin.onboarding.repository.DocumentMetadataRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ChunkingService {

    private final ChunkingStrategyFactory chunkingStrategyFactory;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final ChunkPersistenceService chunkPersistenceService;

    @Transactional(rollbackFor = Exception.class)
    public List<DocumentChunk> chunkDocument(SourceDocument document) {
        Optional<DocumentMetadata> documentEntity = documentMetadataRepository.findByDocumentId(document.documentId());
        if (documentEntity.isEmpty()) throw new CustomDocumentException("Could not find the document");
        // Todo: Read chunking type from api request
        IChunkingStrategy strategy = chunkingStrategyFactory.getChunkingStrategy(ChunkingType.RECURSIVE);
        List<TextChunk> documentChunks = strategy.getChunks(document);
        return chunkPersistenceService.saveChunks(document.documentId(), document.documentName(), documentChunks);
    }

    public List<String> chunkDocumentOld(SourceDocument sourceDocument) {

        int maxSize = 800;
        int overlap = 150;

        List<String> chunks = new ArrayList<>();

        String[] paragraphs = sourceDocument.content().split("\n\n");

        StringBuilder current = new StringBuilder();

        for (String p : paragraphs) {

            if (current.length() + p.length() < maxSize) {
                current.append(p).append("\n\n");
            } else {

                chunks.add(current.toString());

                int start = Math.max(0, current.length() - overlap);
                current = new StringBuilder(current.substring(start));

                current.append(p).append("\n\n");
            }
        }

        if (!current.isEmpty()) {
            chunks.add(current.toString());
        }

        return chunks;
    }
}