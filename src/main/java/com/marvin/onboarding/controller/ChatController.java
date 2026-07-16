package com.marvin.onboarding.controller;

import com.marvin.onboarding.model.ChatResponse;
import com.marvin.onboarding.service.chat.ChatServiceV2;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/chat")
public class ChatController {

    private final ChatServiceV2 chatServiceV2;

    /**
     * Standardized POST endpoint to service conversational queries.
     * Upgraded to return structured JSON responses containing answer, citations, and mapped visual attachments.
     */
    @PostMapping("/v2")
    public ResponseEntity<?> chatV2(@RequestBody Map<String, String> payload) {
        String username = payload.get("username");
        String question = payload.get("message");

        try {
            ChatResponse response = chatServiceV2.chat(username, question);
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(e.getMessage());
        }
    }
}
