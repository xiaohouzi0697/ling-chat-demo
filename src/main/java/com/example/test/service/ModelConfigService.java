package com.example.test.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.test.dto.ModelConfigRequest;
import com.example.test.dto.ModelConfigResponse;
import com.example.test.entity.Conversation;
import com.example.test.entity.ModelConfig;
import com.example.test.exception.BusinessException;
import com.example.test.exception.ResourceNotFoundException;
import com.example.test.mapper.ConversationMapper;
import com.example.test.mapper.ModelConfigMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class ModelConfigService {
    private final ModelConfigMapper modelConfigMapper;
    private final ConversationMapper conversationMapper;
    private final ChatModelService chatModelService;

    public ModelConfigService(ModelConfigMapper modelConfigMapper, ConversationMapper conversationMapper,
                              ChatModelService chatModelService) {
        this.modelConfigMapper = modelConfigMapper;
        this.conversationMapper = conversationMapper;
        this.chatModelService = chatModelService;
    }

    public List<ModelConfigResponse> list() {
        return modelConfigMapper.selectList(Wrappers.lambdaQuery(ModelConfig.class)
                        .orderByDesc(ModelConfig::getUpdatedAt))
                .stream().map(ModelConfigResponse::from).toList();
    }

    @Transactional
    public ModelConfigResponse create(ModelConfigRequest request) {
        if (request.apiKey() == null || request.apiKey().isBlank()) {
            throw new BusinessException("API Key 不能为空");
        }
        ModelConfig config = new ModelConfig();
        apply(config, request, false);
        LocalDateTime now = LocalDateTime.now();
        config.setCreatedAt(now);
        config.setUpdatedAt(now);
        modelConfigMapper.insert(config);
        return ModelConfigResponse.from(config);
    }

    @Transactional
    public ModelConfigResponse update(Long id, ModelConfigRequest request) {
        ModelConfig config = get(id);
        apply(config, request, true);
        config.setUpdatedAt(LocalDateTime.now());
        modelConfigMapper.updateById(config);
        return ModelConfigResponse.from(config);
    }

    @Transactional
    public void delete(Long id) {
        get(id);
        Long used = conversationMapper.selectCount(Wrappers.lambdaQuery(Conversation.class)
                .eq(Conversation::getModelConfigId, id));
        if (used > 0) {
            throw new BusinessException("该模型已用于历史会话，不能删除");
        }
        modelConfigMapper.deleteById(id);
    }

    public String test(ModelConfigRequest request) {
        if (request.apiKey() == null || request.apiKey().isBlank()) {
            throw new BusinessException("测试连接前请填写 API Key");
        }
        ModelConfig config = new ModelConfig();
        apply(config, request, false);
        return chatModelService.test(config);
    }

    /**
     * 使用已有配置测试连接：请求中 API Key 留空时沿用数据库中保存的密钥。
     */
    public String test(Long id, ModelConfigRequest request) {
        ModelConfig stored = get(id);
        ModelConfig config = new ModelConfig();
        config.setApiKey(stored.getApiKey());
        apply(config, request, true);
        return chatModelService.test(config);
    }

    public ModelConfig get(Long id) {
        ModelConfig config = modelConfigMapper.selectById(id);
        if (config == null) {
            throw new ResourceNotFoundException("模型配置不存在");
        }
        return config;
    }

    private void apply(ModelConfig config, ModelConfigRequest request, boolean preserveKey) {
        config.setName(request.name().trim());
        String baseUrl = request.baseUrl().trim();
        config.setBaseUrl(baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl);
        if (!preserveKey || (request.apiKey() != null && !request.apiKey().isBlank())) {
            config.setApiKey(request.apiKey().trim());
        }
        config.setModelName(request.modelName().trim());
        config.setTemperature(request.temperature() == null ? 0.7 : request.temperature());
        config.setMaxTokens(request.maxTokens());
        String prompt = request.systemPrompt();
        config.setSystemPrompt(prompt == null || prompt.isBlank() ? null : prompt.trim());
    }
}
