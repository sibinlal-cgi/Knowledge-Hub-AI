package com.marvin.onboarding.repository;

import com.marvin.onboarding.entity.ChatMessage;
import com.marvin.onboarding.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findTop10ByUserOrderByTimestampDesc(User user);

}