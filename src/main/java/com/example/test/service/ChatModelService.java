package com.example.test.service;

import com.example.test.entity.ChatMessage;
import com.example.test.entity.ModelConfig;
import com.example.test.exception.BusinessException;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.model.chat.response.StreamingChatResponseHandler;
import dev.langchain4j.model.openai.OpenAiChatModel;
import dev.langchain4j.model.openai.OpenAiStreamingChatModel;
import dev.langchain4j.model.output.TokenUsage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.ConnectException;
import java.net.UnknownHostException;
import java.nio.channels.ClosedChannelException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Service
public class ChatModelService {

    private static final Logger log = LoggerFactory.getLogger(ChatModelService.class);

    private final String systemPrompt;
    private final int historyLimit;

    public ChatModelService(@Value("${app.chat.system-prompt}") String systemPrompt,
                            @Value("${app.chat.history-limit}") int historyLimit) {
        this.systemPrompt = systemPrompt;
        this.historyLimit = historyLimit;
    }

    public ChatResult chat(ModelConfig config, List<ChatMessage> history) {
        return execute(config, buildMessages(config, history));
    }

    public String test(ModelConfig config) {
        return execute(config, List.of(UserMessage.from("请仅回复：连接成功"))).content();
    }

    public void stream(ModelConfig config, List<ChatMessage> history, StreamingChatResponseHandler handler) {
        var builder = OpenAiStreamingChatModel.builder()
                .baseUrl(config.getBaseUrl())
                .apiKey(config.getApiKey())
                .modelName(config.getModelName())
                .temperature(config.getTemperature())
                .timeout(Duration.ofSeconds(90));
        if (config.getMaxTokens() != null) {
            builder.maxTokens(config.getMaxTokens());
        }
        OpenAiStreamingChatModel model = builder.build();
        List<dev.langchain4j.data.message.ChatMessage> messages = buildMessages(config, history);
        long startedAt = System.nanoTime();
        log.info("模型调用开始 [stream] 配置={} 模型={} 地址={} 消息数={}",
                config.getName(), config.getModelName(), config.getBaseUrl(), messages.size());
        model.chat(ChatRequest.builder().messages(messages).build(), new StreamingChatResponseHandler() {
            @Override
            public void onPartialResponse(String partialResponse) {
                handler.onPartialResponse(partialResponse);
            }

            @Override
            public void onCompleteResponse(ChatResponse response) {
                long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
                TokenUsage usage = response.tokenUsage();
                log.info("模型调用完成 [stream] 配置={} 模型={} 耗时={}ms 输入tokens={} 输出tokens={}",
                        config.getName(), config.getModelName(), durationMs,
                        usage == null ? null : usage.inputTokenCount(),
                        usage == null ? null : usage.outputTokenCount());
                handler.onCompleteResponse(response);
            }

            @Override
            public void onError(Throwable error) {
                log.warn("模型调用失败 [stream] 配置={} 模型={} 原因={}",
                        config.getName(), config.getModelName(), describeError(config, error), error);
                handler.onError(error);
            }
        });
    }

    public String describeError(ModelConfig config, Throwable throwable) {
        Throwable cause = throwable;
        while (cause != null) {
            if (cause instanceof ConnectException || cause instanceof ClosedChannelException
                    || cause instanceof UnknownHostException) {
                return "无法连接模型服务，请检查 Base URL 和网络：" + config.getBaseUrl();
            }
            cause = cause.getCause();
        }
        String reason = throwable.getMessage();
        return "模型调用失败：" + (reason == null || reason.isBlank()
                ? throwable.getClass().getSimpleName() : reason);
    }

    private List<dev.langchain4j.data.message.ChatMessage> buildMessages(ModelConfig config, List<ChatMessage> history) {
        List<dev.langchain4j.data.message.ChatMessage> messages = new ArrayList<>();
        String prompt = config.getSystemPrompt();
        messages.add(SystemMessage.from(prompt == null || prompt.isBlank() ? systemPrompt : prompt));
        history.stream().skip(Math.max(0, history.size() - historyLimit)).forEach(message -> {
            if ("assistant".equals(message.getRole())) {
                messages.add(AiMessage.from(message.getContent()));
            } else if ("user".equals(message.getRole())) {
                messages.add(UserMessage.from(message.getContent()));
            }
        });
        return messages;
    }

    private ChatResult execute(ModelConfig config, List<dev.langchain4j.data.message.ChatMessage> messages) {
        try {
            var builder = OpenAiChatModel.builder()
                    .baseUrl(config.getBaseUrl())
                    .apiKey(config.getApiKey())
                    .modelName(config.getModelName())
                    .temperature(config.getTemperature())
                    .timeout(Duration.ofSeconds(90))
                    .maxRetries(1);
            if (config.getMaxTokens() != null) {
                builder.maxTokens(config.getMaxTokens());
            }
            OpenAiChatModel model = builder.build();
            long startedAt = System.nanoTime();
            log.info("模型调用开始 [sync] 配置={} 模型={} 地址={} 消息数={}",
                    config.getName(), config.getModelName(), config.getBaseUrl(), messages.size());
            ChatResponse response = model.chat(ChatRequest.builder().messages(messages).build());
            long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt);
            String answer = response.aiMessage().text();
            if (answer == null || answer.isBlank()) {
                throw new BusinessException("模型返回了空内容，请检查模型配置");
            }
            TokenUsage usage = response.tokenUsage();
            log.info("模型调用完成 [sync] 配置={} 模型={} 耗时={}ms 输入tokens={} 输出tokens={} 回复字符={}",
                    config.getName(), config.getModelName(), durationMs,
                    usage == null ? null : usage.inputTokenCount(),
                    usage == null ? null : usage.outputTokenCount(), answer.length());
            return new ChatResult(answer, usage == null ? null : usage.inputTokenCount(),
                    usage == null ? null : usage.outputTokenCount(), durationMs);
        } catch (BusinessException ex) {
            log.warn("模型调用失败 [sync] 配置={} 模型={} 原因={}",
                    config.getName(), config.getModelName(), ex.getMessage());
            throw ex;
        } catch (Exception ex) {
            String reason = describeError(config, ex);
            log.warn("模型调用失败 [sync] 配置={} 模型={} 原因={}",
                    config.getName(), config.getModelName(), reason, ex);
            throw new BusinessException(reason, ex);
        }
    }
}
