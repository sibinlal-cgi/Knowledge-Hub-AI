package com.marvin.onboarding_backend.controller;

import com.marvin.onboarding_backend.model.ChatMessage;
import com.marvin.onboarding_backend.model.User;
import com.marvin.onboarding_backend.rag.vectorstore.InMemoryVectorStore;
import com.marvin.onboarding_backend.repository.ChatMessageRepository;
import com.marvin.onboarding_backend.repository.UserRepository;
import com.marvin.onboarding_backend.service.document.DocumentIngestionService;
import com.marvin.onboarding_backend.service.chat.ResponseCacheService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Admin controller for system management.
 * This controller handles:
 * - View users and chat history
 * - Cache management
 * - Vector store status and reload
 */

@RestController
@RequestMapping("/admin")
public class AdminController {

    private final UserRepository          userRepository;
    private final ChatMessageRepository   chatRepository;
    private final ResponseCacheService    responseCacheService;
    private final InMemoryVectorStore     vectorStore;
    private final DocumentIngestionService ingestionService;

    public AdminController(UserRepository userRepository,
                           ChatMessageRepository chatRepository,
                           ResponseCacheService responseCacheService,
                           InMemoryVectorStore vectorStore,
                           DocumentIngestionService ingestionService) {
        this.userRepository    = userRepository;
        this.chatRepository    = chatRepository;
        this.responseCacheService = responseCacheService;
        this.vectorStore       = vectorStore;
        this.ingestionService  = ingestionService;
    }

    // ── Users & Chats ──────────────────────────────────────────────────────────

    @GetMapping("/users")
    public List<User> users() {
        return userRepository.findAll();
    }

    @GetMapping("/chats")
    public List<ChatMessage> chats() {
        return chatRepository.findAll();
    }

    // ── Vector Store ───────────────────────────────────────────────────────────

    /**
     * Check how many chunks are in RAM right now.
     */
    @GetMapping("/ingest/status")
    public Map<String, Object> ingestStatus() {
        int count = vectorStore.getDocumentCount();
        return Map.of(
                "chunksInMemory", count,
                "message", count == 0
                        ? "Empty. Upload documents via POST /api/documents/ingest"
                        : "Ready with " + count + " chunks."
        );
    }

    /**
     * Reload all embeddings from PostgreSQL into InMemoryVectorStore.
     * Does NOT re-embed anything. Just refreshes RAM from DB.
     * Use this if RAM was cleared without restarting the app.
     */
    @PostMapping("/ingest/reload")
    public Map<String, Object> reloadFromDB() {
        System.out.println("Admin triggered DB reload into RAM");
        int count = ingestionService.reloadFromDB();
        return Map.of(
                "status", "SUCCESS",
                "chunksLoaded", count,
                "message", "Reloaded " + count + " chunks from DB into RAM"
        );
    }

    // ── Cache ──────────────────────────────────────────────────────────────────

    @GetMapping("/cache/stats")
    public Map<String, Object> getCacheStats() {
        return responseCacheService.getCacheStats();
    }

    @PostMapping("/cache/clear")
    public Map<String, String> clearCache() {
        responseCacheService.clearCache();
        return Map.of("status", "success", "message", "Cache cleared successfully");
    }

    @PostMapping("/cache/cleanup-expired")
    public Map<String, String> cleanupExpired() {
        responseCacheService.clearExpiredEntries();
        return Map.of("status", "success", "message", "Expired entries removed");
    }
}