package com.marvin.onboarding_backend.controller;

import com.marvin.onboarding_backend.model.User;
import com.marvin.onboarding_backend.model.ChatMessage;
import com.marvin.onboarding_backend.repository.UserRepository;
import com.marvin.onboarding_backend.repository.ChatMessageRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin")
public class AdminController {

    private final UserRepository userRepository;
    private final ChatMessageRepository chatRepository;

    public AdminController(UserRepository userRepository, ChatMessageRepository chatRepository) {
        this.userRepository = userRepository;
        this.chatRepository = chatRepository;
    }

    @GetMapping("/users")
    public List<User> users() {
        return userRepository.findAll();
    }

    @GetMapping("/chats")
    public List<ChatMessage> chats() {
        return chatRepository.findAll();
    }
}