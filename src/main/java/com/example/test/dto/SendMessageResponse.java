package com.example.test.dto;

public record SendMessageResponse(
        MessageResponse userMessage,
        MessageResponse assistantMessage,
        ConversationSummary conversation
) {
}
