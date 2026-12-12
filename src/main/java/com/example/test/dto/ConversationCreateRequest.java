package com.example.test.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ConversationCreateRequest(
        @NotNull(message = "请选择模型配置") Long modelConfigId,
        @Size(max = 255) String title
) {
}
