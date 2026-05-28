package com.marvin.onboarding.controller;

import com.marvin.onboarding.service.chat.ChatService;
import com.marvin.onboarding.service.chat.ChatServiceV2;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Map;

@RestController
@RequiredArgsConstructor
@RequestMapping("/chat")
public class ChatController {

    private final ChatService chatService;
    private final ChatServiceV2 chatServiceV2;

    @PostMapping
    public ResponseEntity<String> chat(@RequestBody Map<String,String> payload) {

        String username = payload.get("username");
        String question = payload.get("message");

        try{
            String answer = chatService.getResponse(username,question);
            return ResponseEntity.ok(answer);
        }
        catch(IOException e){
            return ResponseEntity.status(500).body(e.getMessage());
        }
    }

    @PostMapping("/v2")
    public ResponseEntity<String> chatV2(@RequestBody Map<String,String> payload){

        String username = payload.get("username");
        String question = payload.get("message");

        try{
            String answer = chatServiceV2.chat(username, question);
            return ResponseEntity.ok(answer);
        }
        catch(Exception e){
            return ResponseEntity.status(500).body(e.getMessage());
        }
    }
}