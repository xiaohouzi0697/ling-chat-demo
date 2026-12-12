package com.example.test.dto;

import java.time.LocalDateTime;

public record ConversationSummary(
        Long id,
        String title,
        Long modelConfigId,
        String modelName,
        String lastMessage,
        long messageCount,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
