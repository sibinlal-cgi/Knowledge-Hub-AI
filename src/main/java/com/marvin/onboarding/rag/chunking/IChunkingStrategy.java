package com.marvin.onboarding.rag.chunking;

import com.marvin.onboarding.model.SourceDocument;
import com.marvin.onboarding.rag.model.TextChunk;

import java.util.List;

public interface IChunkingStrategy {

    List<TextChunk> getChunks(SourceDocument document);
}
