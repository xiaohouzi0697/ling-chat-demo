package com.example.test.service;

public record ChatResult(String content, Integer inputTokens, Integer outputTokens, long durationMs) {
}
