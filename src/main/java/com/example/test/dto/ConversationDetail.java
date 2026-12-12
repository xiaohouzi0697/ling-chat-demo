package com.example.test.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ConversationDetail(
        Long id,
        String title,
        Long modelConfigId,
        String modelName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<MessageResponse> messages
) {
}
