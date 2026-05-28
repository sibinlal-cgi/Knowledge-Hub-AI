package com.marvin.onboarding.model;

import com.marvin.onboarding.entity.ChatMessage;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class ContextRequest {

    private String query;
    private List<RetrievedChunk> chunks;
    private List<ChatMessage> history;

}
