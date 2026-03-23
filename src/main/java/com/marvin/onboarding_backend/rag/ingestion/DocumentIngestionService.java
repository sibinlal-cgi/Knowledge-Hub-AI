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
import java.io.IOException;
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
            System.out.println("📂 Original docs path from config: " + docsPath);
            System.out.println("📂 Resolved to absolute path: " + folder.getAbsolutePath());
            System.out.println("📂 Path exists: " + folder.exists());
            System.out.println("📂 Is directory: " + folder.isDirectory());
            
            if (!folder.exists()) {
                System.out.println("❌ ERROR: Docs folder does not exist at: " + folder.getAbsolutePath());
                System.out.println("💡 Current working directory: " + System.getProperty("user.dir"));
                return;
            }

            File[] files = folder.listFiles();

            if (files == null) {
                System.out.println("❌ No files found in docs folder!");
                return;
            }

            System.out.println("📄 Found " + files.length + " files");
            int chunkCount = 0;
            int apiEmbeddingCount = 0;
            int fallbackEmbeddingCount = 0;

            for (File file : files) {

                if (file.getName().startsWith("~$")) {
                    System.out.println("⏭️  Skipping temp file: " + file.getName());
                    continue;
                }

                System.out.println("📖 Processing: " + file.getName());
                String content;

                if (file.getName().endsWith(".docx")) {

                    try (FileInputStream fis = new FileInputStream(file);
                         XWPFDocument doc = new XWPFDocument(fis);
                         XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {

                        content = extractor.getText();
                        System.out.println("   ✓ Extracted " + content.length() + " characters");
                    }

                } else {
                    content = Files.readString(file.toPath());
                    System.out.println("   ✓ Read " + content.length() + " characters");
                }

                List<String> chunks = chunkingService.chunkDocument(content);
                System.out.println("   ✓ Created " + chunks.size() + " chunks");

                for (String chunk : chunks) {

                    try {
                        List<Double> embedding = embeddingService.embed(chunk);

                        // Track whether this was API or fallback embedding
                        if (embedding != null && !embedding.isEmpty()) {
                            // Simple heuristic: if it's 384 dims it's likely fallback, if 3072 it's API
                            if (embedding.size() == 384) {
                                fallbackEmbeddingCount++;
                            } else {
                                apiEmbeddingCount++;
                            }
                        }

                        vectorStore.add(
                                new VectorDocument(chunk, file.getName(), embedding)
                        );

                        chunkCount++;
                    } catch (IOException e) {
                        // EmbeddingService already handles fallback, so any error here means something else
                        System.out.println("❌ Critical error processing chunk: " + e.getMessage());
                        System.out.println("⏭️  Skipping this chunk and continuing with next...");
                    }
                }
            }

            System.out.println("\n" + "=".repeat(60));
            System.out.println("✅ RAG INGESTION COMPLETED SUCCESSFULLY");
            System.out.println("=".repeat(60));
            System.out.println("📊 Total chunks processed: " + chunkCount);
            System.out.println("🌐 API embeddings used: " + apiEmbeddingCount);
            System.out.println("🔧 Fallback embeddings used: " + fallbackEmbeddingCount);
            System.out.println("📚 Vector store size: " + vectorStore.getDocumentCount() + " documents");
            System.out.println("=".repeat(60) + "\n");
            
            if (chunkCount == 0) {
                System.out.println("⚠️  WARNING: No chunks were created! Check if documents are valid.");
            }

        } catch (Exception e) {
            System.out.println("❌ Error during document ingestion:");
        }
    }
}