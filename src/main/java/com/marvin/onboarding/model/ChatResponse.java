package com.marvin.onboarding.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Enterprise structured response containing chatbot's generated answer,
 * verified resource chunks cited, and dynamic attachments linked relational-wise.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatResponse {
    private String answer;
    private List<String> sources;
    private List<AttachmentDto> attachments;
}
