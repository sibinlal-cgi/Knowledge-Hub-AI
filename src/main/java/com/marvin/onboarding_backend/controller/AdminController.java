package com.marvin.onboarding_backend.controller;

import com.marvin.onboarding_backend.model.User;
import com.marvin.onboarding_backend.model.ChatMessage;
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

    public AdminController(UserRepository userRepository, ChatMessageRepository chatRepository, ResponseCacheService responseCacheService) {
        this.userRepository = userRepository;
        this.chatRepository = chatRepository;
        this.responseCacheService = responseCacheService;
    }

    @GetMapping("/users")
    public List<User> users() {
        return userRepository.findAll();
    }

    @GetMapping("/chats")
    public List<ChatMessage> chats() {
        return chatRepository.findAll();
    }

    // ================== CACHE MANAGEMENT ENDPOINTS ==================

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

