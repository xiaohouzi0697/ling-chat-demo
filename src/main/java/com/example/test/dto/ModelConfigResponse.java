package com.example.test.dto;

import com.example.test.entity.ModelConfig;

import java.time.LocalDateTime;

public record ModelConfigResponse(
        Long id,
        String name,
        String baseUrl,
        String modelName,
        Double temperature,
        Integer maxTokens,
        String systemPrompt,
        String apiKeyMasked,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static ModelConfigResponse from(ModelConfig config) {
        String key = config.getApiKey();
        String masked = key == null || key.isBlank() ? "" : "••••••••" + key.substring(Math.max(0, key.length() - 4));
        return new ModelConfigResponse(config.getId(), config.getName(), config.getBaseUrl(),
                config.getModelName(), config.getTemperature(), config.getMaxTokens(), config.getSystemPrompt(),
                masked, config.getCreatedAt(), config.getUpdatedAt());
    }
}
