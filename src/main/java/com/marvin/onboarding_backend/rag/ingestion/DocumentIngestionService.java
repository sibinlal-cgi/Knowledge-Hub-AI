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
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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

    // ============================================================
    // STARTUP — Only loads existing embeddings from DB into RAM
    // NO chunking, NO embedding API calls, NO file processing
    // Just fast DB → RAM load so chatbot works immediately
    // ============================================================
    @PostConstruct
    public void loadFromDatabaseOnStartup() {
        System.out.println("\n" + "=".repeat(60));
        System.out.println("🚀 APP STARTUP — Loading embeddings from DB into RAM");
        System.out.println("=".repeat(60));

        List<VectorDocument> allDocs = persistenceService.loadAllFromDB();

        if (allDocs.isEmpty()) {
            System.out.println("⚠️  No embeddings found in DB.");
            System.out.println("💡 Call POST /admin/ingest to embed your documents.");
        } else {
            for (VectorDocument doc : allDocs) {
                vectorStore.add(doc);
            }
            System.out.println("✅ Loaded " + allDocs.size()
                    + " chunks from DB into RAM. Chatbot is ready!");
        }

        System.out.println("=".repeat(60) + "\n");
    }

    // ============================================================
    // MANUAL INGESTION — Called via POST /admin/ingest
    // This is the ONLY place that calls the Gemini Embedding API
    // Runs chunking + embedding + saves to DB + loads into RAM
    // ============================================================
    public Map<String, Object> ingestDocuments() {

        int loadedFromDB = 0;
        int freshlyEmbedded = 0;
        int skipped = 0;
        StringBuilder log = new StringBuilder();

        try {
            File folder = new File(docsPath);
            log.append("📂 Docs path: ").append(folder.getAbsolutePath()).append("\n");

            if (!folder.exists() || !folder.isDirectory()) {
                log.append("❌ Docs folder does not exist!\n");
                return buildResult("ERROR", loadedFromDB, freshlyEmbedded, skipped, log.toString());
            }

            File[] files = folder.listFiles();
            if (files == null || files.length == 0) {
                log.append("❌ No files found in docs folder!\n");
                return buildResult("ERROR", loadedFromDB, freshlyEmbedded, skipped, log.toString());
            }

            log.append("📄 Found ").append(files.length).append(" files\n");

            // Clear RAM store before re-loading
            // so we don't have duplicates if ingest is called multiple times
            vectorStore.clear();
            log.append("🗑️  Cleared in-memory store\n\n");

            for (File file : files) {

                // Skip Word temp files
                if (file.getName().startsWith("~$")) {
                    log.append("⏭️  Skipping temp file: ").append(file.getName()).append("\n");
                    skipped++;
                    continue;
                }

                String fileName = file.getName();
                log.append("📖 Processing: ").append(fileName).append("\n");

                // ── Step 1: Read file content ────────────────────────────
                String content;
                try {
                    content = extractContent(file);
                } catch (Exception e) {
                    log.append("❌ Failed to read: ").append(fileName)
                            .append(" → ").append(e.getMessage()).append("\n");
                    skipped++;
                    continue;
                }

                if (content == null || content.isBlank()) {
                    log.append("⚠️  Empty content: ").append(fileName).append("\n");
                    skipped++;
                    continue;
                }

                // ── Step 2: Compute file hash ────────────────────────────
                String fileHash = persistenceService.computeFileHash(content);

                // ── Step 3: Check DB ─────────────────────────────────────
                boolean alreadyInDB = persistenceService.hasEmbeddingsForSource(fileName);
                boolean contentChanged = alreadyInDB
                        && persistenceService.hasContentChanged(fileName, content);

                if (alreadyInDB && !contentChanged) {
                    // ✅ Unchanged — load from DB, no API call
                    log.append("   ✅ Unchanged — loading from DB (no API call)\n");
                    List<VectorDocument> cached = persistenceService.loadFromDB(fileName);
                    cached.forEach(vectorStore::add);
                    loadedFromDB += cached.size();

                } else {
                    // 🆕 New or changed — embed via API
                    if (contentChanged) {
                        log.append("   🔄 Content changed — re-embedding\n");
                        persistenceService.deleteEmbeddingsForSource(fileName);
                    } else {
                        log.append("   🆕 New file — embedding for first time\n");
                    }

                    List<String> chunks = chunkingService.chunkDocument(content);
                    log.append("   ✓ Created ").append(chunks.size()).append(" chunks\n");

                    for (String chunk : chunks) {
                        try {
                            List<Double> embedding = embeddingService.embed(chunk);
                            persistenceService.saveChunk(fileName, chunk, embedding, fileHash);
                            vectorStore.add(new VectorDocument(chunk, fileName, embedding));
                            freshlyEmbedded++;
                        } catch (IOException e) {
                            log.append("❌ Chunk embedding failed: ")
                                    .append(e.getMessage()).append("\n");
                        }
                    }
                }
            }

        } catch (Exception e) {
            log.append("❌ Critical error: ").append(e.getMessage()).append("\n");
            return buildResult("ERROR", loadedFromDB, freshlyEmbedded, skipped, log.toString());
        }

        return buildResult("SUCCESS", loadedFromDB, freshlyEmbedded, skipped, log.toString());
    }

    // ── Private helpers ───────────────────────────────────────────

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

    private Map<String, Object> buildResult(String status,
                                            int loadedFromDB,
                                            int freshlyEmbedded,
                                            int skipped,
                                            String log) {
        // Print to terminal as well
        System.out.println("\n" + "=".repeat(60));
        System.out.println("✅ INGESTION COMPLETE — " + status);
        System.out.println("=".repeat(60));
        System.out.println("📦 Loaded from DB (no API):  " + loadedFromDB);
        System.out.println("🌐 Freshly embedded via API: " + freshlyEmbedded);
        System.out.println("⏭️  Skipped:                  " + skipped);
        System.out.println("📚 Total in vector store:    " + vectorStore.getDocumentCount());
        System.out.println("=".repeat(60) + "\n");

        Map<String, Object> result = new HashMap<>();
        result.put("status", status);
        result.put("loadedFromDB", loadedFromDB);
        result.put("freshlyEmbedded", freshlyEmbedded);
        result.put("skipped", skipped);
        result.put("totalInVectorStore", vectorStore.getDocumentCount());
        result.put("log", log);
        return result;
    }
}