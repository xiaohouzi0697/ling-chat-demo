package com.example.test.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.example.test.dto.ConversationCreateRequest;
import com.example.test.dto.ConversationDetail;
import com.example.test.dto.ConversationSummary;
import com.example.test.dto.MessageResponse;
import com.example.test.dto.SendMessageResponse;
import com.example.test.dto.StreamDoneResponse;
import com.example.test.dto.StreamStartResponse;
import com.example.test.entity.ChatMessage;
import com.example.test.entity.Conversation;
import com.example.test.entity.ModelConfig;
import com.example.test.exception.BusinessException;
import com.example.test.exception.ResourceNotFoundException;
import com.example.test.mapper.ChatMessageMapper;
import com.example.test.mapper.ConversationMapper;
import com.example.test.mapper.ModelConfigMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class ConversationService {
    private static final Logger log = LoggerFactory.getLogger(ConversationService.class);

    private final ConversationMapper conversationMapper;
    private final ChatMessageMapper messageMapper;
    private final ModelConfigMapper modelConfigMapper;
    private final ModelConfigService modelConfigService;
    private final ChatModelService chatModelService;
    private final ObjectMapper objectMapper;
    private final Executor chatStreamExecutor;

    public ConversationService(ConversationMapper conversationMapper, ChatMessageMapper messageMapper,
                               ModelConfigMapper modelConfigMapper, ModelConfigService modelConfigService,
                               ChatModelService chatModelService, ObjectMapper objectMapper,
                               @Qualifier("chatStreamExecutor") Executor chatStreamExecutor) {
        this.conversationMapper = conversationMapper;
        this.messageMapper = messageMapper;
        this.modelConfigMapper = modelConfigMapper;
        this.modelConfigService = modelConfigService;
        this.chatModelService = chatModelService;
        this.objectMapper = objectMapper;
        this.chatStreamExecutor = chatStreamExecutor;
    }

    public List<ConversationSummary> list() {
        return conversationMapper.selectList(Wrappers.lambdaQuery(Conversation.class)
                        .orderByDesc(Conversation::getUpdatedAt))
                .stream().map(this::toSummary).toList();
    }

    public ConversationDetail get(Long id) {
        Conversation conversation = find(id);
        ModelConfig model = modelConfigService.get(conversation.getModelConfigId());
        List<MessageResponse> messages = messageMapper.selectList(Wrappers.lambdaQuery(ChatMessage.class)
                        .eq(ChatMessage::getConversationId, id).orderByAsc(ChatMessage::getId))
                .stream().map(MessageResponse::from).toList();
        return new ConversationDetail(conversation.getId(), conversation.getTitle(), model.getId(), model.getName(),
                conversation.getCreatedAt(), conversation.getUpdatedAt(), messages);
    }

    @Transactional
    public ConversationDetail create(ConversationCreateRequest request) {
        ModelConfig model = modelConfigService.get(request.modelConfigId());
        Conversation conversation = new Conversation();
        conversation.setModelConfigId(model.getId());
        conversation.setTitle(request.title() == null || request.title().isBlank() ? "新会话" : request.title().trim());
        LocalDateTime now = LocalDateTime.now();
        conversation.setCreatedAt(now);
        conversation.setUpdatedAt(now);
        conversationMapper.insert(conversation);
        return get(conversation.getId());
    }

    @Transactional
    public SendMessageResponse send(Long conversationId, String content) {
        Conversation conversation = find(conversationId);
        ModelConfig model = modelConfigService.get(conversation.getModelConfigId());
        String text = content.trim();
        LocalDateTime now = LocalDateTime.now();
        updateTitle(conversation, text, now);

        ChatMessage user = saveMessage(conversationId, "user", text, now);
        List<ChatMessage> history = loadHistory(conversationId);
        ChatResult result = chatModelService.chat(model, history);
        ChatMessage assistant = saveAssistantMessage(conversationId, result, LocalDateTime.now(), false);
        conversation.setUpdatedAt(assistant.getCreatedAt());
        conversationMapper.updateById(conversation);
        log.info("同步消息完成 会话={} 模型={} 耗时={}ms 输入tokens={} 输出tokens={}",
                conversationId, model.getName(), result.durationMs(), result.inputTokens(), result.outputTokens());
        return new SendMessageResponse(MessageResponse.from(user), MessageResponse.from(assistant), toSummary(conversation));
    }

    public SseEmitter sendStream(Long conversationId, String content) {
        long startedAt = System.nanoTime();
        Conversation conversation = find(conversationId);
        ModelConfig model = modelConfigService.get(conversation.getModelConfigId());
        String text = content.trim();
        LocalDateTime now = LocalDateTime.now();
        updateTitle(conversation, text, now);
        ChatMessage user = saveMessage(conversationId, "user", text, now);
        List<ChatMessage> history = loadHistory(conversationId);
        log.info("流式消息开始 会话={} 模型={} 问题字符={} 历史消息数={}",
                conversationId, model.getName(), text.length(), history.size());

        SseEmitter emitter = new SseEmitter(120_000L);
        AtomicBoolean active = new AtomicBoolean(true);
        emitter.onTimeout(() -> {
            active.set(false);
            emitter.complete();
        });
        emitter.onError(error -> active.set(false));
        emitter.onCompletion(() -> active.set(false));

        boolean started = emit(emitter, active, "start",
                new StreamStartResponse(MessageResponse.from(user), toSummary(conversation)));
        if (!started) {
            return emitter;
        }

        chatStreamExecutor.execute(() -> {
            StringBuilder answer = new StringBuilder();
            try {
                chatModelService.stream(model, history, new StreamingChatResponseHandler() {
                    @Override
                    public void onPartialResponse(String partialResponse) {
                        if (partialResponse == null || partialResponse.isEmpty() || !active.get()) {
                            return;
                        }
                        answer.append(partialResponse);
                        emit(emitter, active, "delta", Map.of("content", partialResponse));
                    }

                    @Override
                    public void onCompleteResponse(ChatResponse response) {
                        try {
                            if (!active.get()) {
                                saveStoppedAnswer(conversationId, answer.toString(), startedAt, conversation);
                                return;
                            }
                            String fullAnswer = answer.toString();
                            if (fullAnswer.isBlank() && response.aiMessage() != null) {
                                fullAnswer = response.aiMessage().text();
                            }
                            if (fullAnswer == null || fullAnswer.isBlank()) {
                                throw new BusinessException("模型返回了空内容，请检查模型配置");
                            }
                            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
                            Integer inputTokens = response.tokenUsage() == null
                                    ? null : response.tokenUsage().inputTokenCount();
                            Integer outputTokens = response.tokenUsage() == null
                                    ? null : response.tokenUsage().outputTokenCount();
                            ChatResult result = new ChatResult(fullAnswer, inputTokens, outputTokens, durationMs);
                            ChatMessage assistant = saveAssistantMessage(conversationId, result, LocalDateTime.now(), false);
                            conversation.setUpdatedAt(assistant.getCreatedAt());
                            conversationMapper.updateById(conversation);
                            emit(emitter, active, "done",
                                    new StreamDoneResponse(MessageResponse.from(assistant), toSummary(conversation)));
                            log.info("流式消息完成 会话={} 耗时={}ms 输入tokens={} 输出tokens={} 回复字符={}",
                                    conversationId, durationMs, inputTokens, outputTokens, fullAnswer.length());
                        } catch (Exception ex) {
                            log.warn("流式消息保存失败 会话={} 原因={}", conversationId, ex.getMessage(), ex);
                            emit(emitter, active, "error", Map.of("message", "保存模型回复失败，请稍后重试"));
                        } finally {
                            emitter.complete();
                        }
                    }

                    @Override
                    public void onError(Throwable error) {
                        if (!active.get()) {
                            saveStoppedAnswer(conversationId, answer.toString(), startedAt, conversation);
                            emitter.complete();
                            return;
                        }
                        log.warn("流式消息失败 会话={} 原因={}", conversationId,
                                chatModelService.describeError(model, error), error);
                        emit(emitter, active, "error", Map.of("message", chatModelService.describeError(model, error)));
                        emitter.complete();
                    }
                });
            } catch (Exception ex) {
                log.warn("流式消息失败 会话={} 原因={}", conversationId,
                        chatModelService.describeError(model, ex), ex);
                emit(emitter, active, "error", Map.of("message", chatModelService.describeError(model, ex)));
                emitter.complete();
            }
        });
        return emitter;
    }

    @Transactional
    public void delete(Long id) {
        find(id);
        messageMapper.delete(Wrappers.lambdaQuery(ChatMessage.class).eq(ChatMessage::getConversationId, id));
        conversationMapper.deleteById(id);
    }

    private void updateTitle(Conversation conversation, String text, LocalDateTime now) {
        if ("新会话".equals(conversation.getTitle())) {
            conversation.setTitle(text.length() > 24 ? text.substring(0, 24) + "…" : text);
        }
        conversation.setUpdatedAt(now);
        conversationMapper.updateById(conversation);
    }

    private List<ChatMessage> loadHistory(Long conversationId) {
        return messageMapper.selectList(Wrappers.lambdaQuery(ChatMessage.class)
                .eq(ChatMessage::getConversationId, conversationId).orderByAsc(ChatMessage::getId));
    }

    private boolean emit(SseEmitter emitter, AtomicBoolean active, String event, Object data) {
        if (!active.get()) {
            return false;
        }
        try {
            emitter.send(SseEmitter.event().name(event).data(objectMapper.writeValueAsString(data)));
            return true;
        } catch (IOException | IllegalStateException ex) {
            active.set(false);
            return false;
        } catch (Exception ex) {
            active.set(false);
            emitErrorFallback(emitter, event);
            return false;
        }
    }

    private void emitErrorFallback(SseEmitter emitter, String event) {
        try {
            emitter.send(SseEmitter.event().name("error").data("{\"message\":\"流式响应中断，请重试\"}"));
        } catch (Exception ignored) {
            // The client has already disconnected.
        }
    }

    private Conversation find(Long id) {
        Conversation conversation = conversationMapper.selectById(id);
        if (conversation == null) {
            throw new ResourceNotFoundException("会话不存在或已删除");
        }
        return conversation;
    }

    private ChatMessage saveMessage(Long conversationId, String role, String content, LocalDateTime createdAt) {
        ChatMessage message = new ChatMessage();
        message.setConversationId(conversationId);
        message.setRole(role);
        message.setContent(content);
        message.setCreatedAt(createdAt);
        messageMapper.insert(message);
        return message;
    }

    private ChatMessage saveAssistantMessage(Long conversationId, ChatResult result, LocalDateTime createdAt,
                                             boolean stopped) {
        ChatMessage message = new ChatMessage();
        message.setConversationId(conversationId);
        message.setRole("assistant");
        message.setContent(result.content());
        message.setInputTokens(result.inputTokens());
        message.setOutputTokens(result.outputTokens());
        message.setDurationMs(result.durationMs());
        message.setStopped(stopped);
        message.setCreatedAt(createdAt);
        messageMapper.insert(message);
        return message;
    }

    private void saveStoppedAnswer(Long conversationId, String content, long startedAt, Conversation conversation) {
        if (content == null || content.isBlank()) {
            log.info("客户端已停止生成，尚无已生成内容 会话={}", conversationId);
            return;
        }
        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
        ChatResult result = new ChatResult(content, null, null, durationMs);
        ChatMessage assistant = saveAssistantMessage(conversationId, result, LocalDateTime.now(), true);
        conversation.setUpdatedAt(assistant.getCreatedAt());
        conversationMapper.updateById(conversation);
        log.info("客户端已停止生成，保存已生成内容 会话={} 字符={} 耗时={}ms",
                conversationId, content.length(), durationMs);
    }

    private ConversationSummary toSummary(Conversation conversation) {
        ModelConfig model = modelConfigMapper.selectById(conversation.getModelConfigId());
        ChatMessage last = messageMapper.selectOne(Wrappers.lambdaQuery(ChatMessage.class)
                .eq(ChatMessage::getConversationId, conversation.getId())
                .orderByDesc(ChatMessage::getId).last("LIMIT 1"));
        long count = messageMapper.selectCount(Wrappers.lambdaQuery(ChatMessage.class)
                .eq(ChatMessage::getConversationId, conversation.getId()));
        return new ConversationSummary(conversation.getId(), conversation.getTitle(), conversation.getModelConfigId(),
                model == null ? "未知模型" : model.getName(), last == null ? "" : last.getContent(), count,
                conversation.getCreatedAt(), conversation.getUpdatedAt());
    }
}
