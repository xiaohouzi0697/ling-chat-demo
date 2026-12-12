package com.example.test.dto;

import com.example.test.entity.ChatMessage;

import java.time.LocalDateTime;

public record MessageResponse(
        Long id,
        String role,
        String content,
        Integer inputTokens,
        Integer outputTokens,
        Long durationMs,
        boolean stopped,
        LocalDateTime createdAt
) {
    public static MessageResponse from(ChatMessage message) {
        return new MessageResponse(message.getId(), message.getRole(), message.getContent(),
                message.getInputTokens(), message.getOutputTokens(), message.getDurationMs(),
                Boolean.TRUE.equals(message.getStopped()), message.getCreatedAt());
    }
}
