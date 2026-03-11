package com.marvin.onboarding_backend.service;

import com.marvin.onboarding_backend.model.ChatMessage;
import com.marvin.onboarding_backend.model.User;
import com.marvin.onboarding_backend.repository.ChatMessageRepository;
import com.marvin.onboarding_backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.Collections;
import java.util.List;

@Service
public class ChatService {

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private DocumentService documentService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ChatMessageRepository chatRepository;

    public String getResponse(String username,String userMessage) throws IOException {

        if(userMessage == null || userMessage.isBlank()){
            throw new IOException("Empty message");
        }

        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new IOException("User not found"));

        List<ChatMessage> history =
                chatRepository.findTop10ByUserOrderByTimestampDesc(user);

        Collections.reverse(history);

        StringBuilder historyText = new StringBuilder();

        for(ChatMessage m : history){
            historyText.append(m.getRole())
                    .append(": ")
                    .append(m.getMessage())
                    .append("\n");
        }

        String context = documentService.getTopKRelevant(userMessage,3);

        String answer;

        if(context == null || context.isBlank()){
            answer = geminiService.chatGeneral(userMessage);
        }
        else{
            answer = geminiService.askQuestionWithHistory(
                    userMessage,
                    context,
                    historyText.toString()
            );
        }

        chatRepository.save(new ChatMessage(user,"USER",userMessage));
        chatRepository.save(new ChatMessage(user,"BOT",answer));

        return answer;
    }
}