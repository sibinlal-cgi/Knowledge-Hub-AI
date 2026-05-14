package com.marvin.onboarding_backend.controller;

import com.marvin.onboarding_backend.service.chat.ChatService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/chat")
public class ChatController {

    @Autowired
    private ChatService chatService;

    @PostMapping
    public ResponseEntity<String> chat(@RequestBody Map<String,String> payload){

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
}