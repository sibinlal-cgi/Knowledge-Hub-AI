package com.marvin.onboarding_backend.repository;

import com.marvin.onboarding_backend.model.ChatMessage;
import com.marvin.onboarding_backend.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findTop10ByUserOrderByTimestampDesc(User user);

}