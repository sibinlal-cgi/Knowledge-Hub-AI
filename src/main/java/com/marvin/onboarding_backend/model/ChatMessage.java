package com.marvin.onboarding_backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "chat_messages")
public class ChatMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    private String role;

    @Column(columnDefinition = "TEXT")
    private String message;

    private LocalDateTime timestamp;

    public ChatMessage() {}

    public ChatMessage(User user, String role, String message) {
        this.user = user;
        this.role = role;
        this.message = message;
        this.timestamp = LocalDateTime.now();
    }

    public Long getId() { return id; }

    public User getUser() { return user; }

    public String getRole() { return role; }

    public String getMessage() { return message; }

    public LocalDateTime getTimestamp() { return timestamp; }
}