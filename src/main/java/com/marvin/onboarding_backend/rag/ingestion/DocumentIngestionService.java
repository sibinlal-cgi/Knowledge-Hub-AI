package com.marvin.onboarding_backend.rag.ingestion;

import com.marvin.onboarding_backend.rag.embedding.EmbeddingService;
import com.marvin.onboarding_backend.rag.model.VectorDocument;
import com.marvin.onboarding_backend.rag.vectorstore.InMemoryVectorStore;
import com.marvin.onboarding_backend.service.EmbeddingPersistenceService;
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
    private final EmbeddingPersistenceService persistenceService;

    @Value("${marvin.docs.path}")
    private String docsPath;

    public DocumentIngestionService(
            ChunkingService chunkingService,
            EmbeddingService embeddingService,
            InMemoryVectorStore vectorStore,
            EmbeddingPersistenceService persistenceService) {

        this.chunkingService = chunkingService;
        this.embeddingService = embeddingService;
        this.vectorStore = vectorStore;
        this.persistenceService = persistenceService;
    }

    @PostConstruct
    public void ingestDocuments() {

        try {
            File folder = new File(docsPath);
            System.out.println("📂 Docs path: " + folder.getAbsolutePath());

            if (!folder.exists() || !folder.isDirectory()) {
                System.out.println("❌ Docs folder does not exist: " + folder.getAbsolutePath());
                return;
            }

            File[] files = folder.listFiles();
            if (files == null || files.length == 0) {
                System.out.println("❌ No files found in docs folder!");
                return;
            }

            System.out.println("📄 Found " + files.length + " files to process");

            int loadedFromDB = 0;
            int freshlyEmbedded = 0;
            int skipped = 0;

            for (File file : files) {

                if (file.getName().startsWith("~$")) {
                    System.out.println("⏭️  Skipping temp file: " + file.getName());
                    skipped++;
                    continue;
                }

                String fileName = file.getName();
                System.out.println("\n📖 Processing: " + fileName);

                // ── STEP 1: Read file content ────────────────────────────
                String content;
                try {
                    content = extractContent(file);
                } catch (Exception e) {
                    System.out.println("❌ Failed to read file: " + fileName + " → " + e.getMessage());
                    skipped++;
                    continue;
                }

                if (content == null || content.isBlank()) {
                    System.out.println("⚠️  Empty content in: " + fileName + ", skipping.");
                    skipped++;
                    continue;
                }

                // ── STEP 2: Compute file-level hash ONCE ────────────────
                // This is the MD5 of the FULL file content.
                // All chunks will store this same hash so we can detect file changes.
                String fileHash = persistenceService.computeFileHash(content);

                // ── STEP 3: Check DB ─────────────────────────────────────
                boolean alreadyInDB = persistenceService.hasEmbeddingsForSource(fileName);
                boolean contentChanged = alreadyInDB && persistenceService.hasContentChanged(fileName, content);

                if (alreadyInDB && !contentChanged) {
                    // ✅ Already embedded and unchanged — load from DB, no API call
                    System.out.println("   ✅ Found in DB — loading embeddings (no API call)");
                    List<VectorDocument> cachedDocs = persistenceService.loadFromDB(fileName);
                    for (VectorDocument doc : cachedDocs) {
                        vectorStore.add(doc);
                    }
                    loadedFromDB += cachedDocs.size();

                } else {

                    if (contentChanged) {
                        System.out.println("   🔄 Content changed — re-embedding: " + fileName);
                        persistenceService.deleteEmbeddingsForSource(fileName);
                    } else {
                        System.out.println("   🆕 New file — embedding for first time: " + fileName);
                    }

                    // ── STEP 4: Chunk → Embed → Save to DB ──────────────
                    List<String> chunks = chunkingService.chunkDocument(content);
                    System.out.println("   ✓ Created " + chunks.size() + " chunks");

                    for (String chunk : chunks) {
                        try {
                            List<Double> embedding = embeddingService.embed(chunk);

                            // ✅ Pass fileHash (full-file MD5), NOT chunk hash
                            persistenceService.saveChunk(fileName, chunk, embedding, fileHash);

                            vectorStore.add(new VectorDocument(chunk, fileName, embedding));
                            freshlyEmbedded++;

                        } catch (IOException e) {
                            System.out.println("❌ Error embedding chunk: " + e.getMessage() + " — skipping.");
                        }
                    }
                }
            }

            // ── Summary ──────────────────────────────────────────────────
            System.out.println("\n" + "=".repeat(60));
            System.out.println("✅ INGESTION COMPLETE");
            System.out.println("=".repeat(60));
            System.out.println("📦 Loaded from DB (no API):  " + loadedFromDB + " chunks");
            System.out.println("🌐 Freshly embedded via API: " + freshlyEmbedded + " chunks");
            System.out.println("⏭️  Skipped files:            " + skipped);
            System.out.println("📚 Total in vector store:    " + vectorStore.getDocumentCount());
            System.out.println("=".repeat(60) + "\n");

        } catch (Exception e) {
            System.out.println("❌ Critical error during ingestion: " + e.getMessage());
            e.printStackTrace();
        }
    }

    // ── Private helpers ───────────────────────────────────────────────

    private String extractContent(File file) throws Exception {
        String name = file.getName().toLowerCase();

        if (name.endsWith(".docx")) {
            try (FileInputStream fis = new FileInputStream(file);
                 XWPFDocument doc = new XWPFDocument(fis);
                 XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
                return extractor.getText();
            }
        } else if (name.endsWith(".txt") || name.endsWith(".md")) {
            return Files.readString(file.toPath());
        } else {
            System.out.println("⚠️  Unsupported file type: " + file.getName());
            return null;
        }
    }
}