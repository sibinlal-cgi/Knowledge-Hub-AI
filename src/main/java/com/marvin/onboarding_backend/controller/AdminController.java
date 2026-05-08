package com.marvin.onboarding_backend.controller;

import com.marvin.onboarding_backend.model.User;
import com.marvin.onboarding_backend.model.ChatMessage;
import com.marvin.onboarding_backend.rag.ingestion.DocumentIngestionService;
import com.marvin.onboarding_backend.rag.vectorstore.InMemoryVectorStore;
import com.marvin.onboarding_backend.repository.UserRepository;
import com.marvin.onboarding_backend.repository.ChatMessageRepository;
import com.marvin.onboarding_backend.service.ResponseCacheService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final ChatMessageRepository chatRepository;
    private final ResponseCacheService responseCacheService;
    private final DocumentIngestionService documentIngestionService;
    private final InMemoryVectorStore vectorStore;

    public AdminController(UserRepository userRepository,
                           ChatMessageRepository chatRepository,
                           ResponseCacheService responseCacheService,
                           DocumentIngestionService documentIngestionService,
                           InMemoryVectorStore vectorStore) {
        this.userRepository = userRepository;
        this.chatRepository = chatRepository;
        this.responseCacheService = responseCacheService;
        this.documentIngestionService = documentIngestionService;
        this.vectorStore = vectorStore;
    }

    // ==================== USER & CHAT ====================

    @GetMapping("/users")
    public List<User> users() {
        return userRepository.findAll();
    }

    @GetMapping("/chats")
    public List<ChatMessage> chats() {
        return chatRepository.findAll();
    }

    // ==================== INGESTION ====================

    /**
     * Trigger full document ingestion manually.
     *
     * What it does:
     * - Reads all files from /docs folder
     * - Unchanged files → load from DB (no API call)
     * - New or changed files → chunk + embed via Gemini API + save to DB
     * - Reloads everything into InMemoryVectorStore
     *
     * Call this when:
     * - You added a new document to /docs
     * - You edited an existing document
     * - First time setting up (DB is empty)
     */
    @PostMapping("/ingest")
    public Map<String, Object> ingest() {
        System.out.println("🚀 Manual ingestion triggered by admin");
        return documentIngestionService.ingestDocuments();
    }

    /**
     * Check current status of the vector store.
     * Shows how many chunks are loaded in RAM right now.
     */
    @GetMapping("/ingest/status")
    public Map<String, Object> ingestStatus() {
        return Map.of(
                "chunksInMemory", vectorStore.getDocumentCount(),
                "message", vectorStore.getDocumentCount() == 0
                        ? "Vector store is empty. Call POST /admin/ingest to load documents."
                        : "Vector store is ready with " + vectorStore.getDocumentCount() + " chunks."
        );
    }

    // ==================== CACHE ====================

    @GetMapping("/cache/stats")
    public Map<String, Object> getCacheStats() {
        System.out.println("📊 Admin requested cache statistics");
        return responseCacheService.getCacheStats();
    }

    @PostMapping("/cache/clear")
    public Map<String, String> clearCache() {
        System.out.println("🗑️  Admin cleared response cache");
        responseCacheService.clearCache();
        return Map.of("status", "success", "message", "Response cache cleared successfully");
    }

    @PostMapping("/cache/cleanup-expired")
    public Map<String, String> cleanupExpired() {
        System.out.println("🧹 Admin triggered cache cleanup");
        responseCacheService.clearExpiredEntries();
        return Map.of("status", "success", "message", "Expired cache entries cleaned");
    }
}