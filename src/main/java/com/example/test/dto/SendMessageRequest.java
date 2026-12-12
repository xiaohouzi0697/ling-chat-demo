package com.example.test.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SendMessageRequest(
        @NotBlank(message = "消息内容不能为空") @Size(max = 20000, message = "单条消息不能超过 20000 字") String content
) {
}
