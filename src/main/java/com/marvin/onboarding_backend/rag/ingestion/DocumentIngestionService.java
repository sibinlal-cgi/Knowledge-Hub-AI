package com.marvin.onboarding_backend.rag.ingestion;

import com.marvin.onboarding_backend.rag.embedding.EmbeddingService;
import com.marvin.onboarding_backend.rag.model.VectorDocument;
import com.marvin.onboarding_backend.rag.vectorstore.InMemoryVectorStore;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.util.List;

@Service
public class DocumentIngestionService {

    private final ChunkingService chunkingService;
    private final EmbeddingService embeddingService;
    private final InMemoryVectorStore vectorStore;

    @Value("${marvin.docs.path}")
    private String docsPath;

    public DocumentIngestionService(
            ChunkingService chunkingService,
            EmbeddingService embeddingService,
            InMemoryVectorStore vectorStore) {

        this.chunkingService = chunkingService;
        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
    }

    @PostConstruct
    public void ingestDocuments() {

        try {

            File folder = new File(docsPath);
            File[] files = folder.listFiles();

            if (files == null) return;

            int chunkCount = 0;

            for (File file : files) {

                if (file.getName().startsWith("~$")) continue;

                String content;

                if (file.getName().endsWith(".docx")) {

                    try (FileInputStream fis = new FileInputStream(file);
                         XWPFDocument doc = new XWPFDocument(fis);
                         XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {

                        content = extractor.getText();
                    }

                } else {
                    content = Files.readString(file.toPath());
                }

                List<String> chunks = chunkingService.chunkDocument(content);

                for (String chunk : chunks) {

                    List<Double> embedding = embeddingService.embed(chunk);

                    vectorStore.add(
                            new VectorDocument(chunk, file.getName(), embedding)
                    );

                    chunkCount++;
                }
            }

            System.out.println("RAG ingestion completed. Chunks: " + chunkCount);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}