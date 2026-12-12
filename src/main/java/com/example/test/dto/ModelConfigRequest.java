package com.example.test.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ModelConfigRequest(
        @NotBlank(message = "配置名称不能为空") @Size(max = 100) String name,
        @NotBlank(message = "接口地址不能为空") @Size(max = 500) String baseUrl,
        @Size(max = 500) String apiKey,
        @NotBlank(message = "模型名称不能为空") @Size(max = 200) String modelName,
        @DecimalMin(value = "0.0", message = "温度不能小于 0")
        @DecimalMax(value = "2.0", message = "温度不能大于 2") Double temperature,
        @Min(value = 1, message = "最大 Token 数必须大于 0")
        @Max(value = 32768, message = "最大 Token 数不能超过 32768") Integer maxTokens,
        @Size(max = 2000, message = "系统提示词不能超过 2000 个字符") String systemPrompt
) {
}
