package com.example.test.controller;

import com.example.test.dto.ConversationCreateRequest;
import com.example.test.dto.ConversationDetail;
import com.example.test.dto.ConversationSummary;
import com.example.test.dto.SendMessageRequest;
import com.example.test.dto.SendMessageResponse;
import com.example.test.service.ConversationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {
    private final ConversationService conversationService;

    public ConversationController(ConversationService conversationService) {
        this.conversationService = conversationService;
    }

    @GetMapping
    public List<ConversationSummary> list() {
        return conversationService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ConversationDetail create(@Valid @RequestBody ConversationCreateRequest request) {
        return conversationService.create(request);
    }

    @GetMapping("/{id}")
    public ConversationDetail get(@PathVariable Long id) {
        return conversationService.get(id);
    }

    @PostMapping("/{id}/messages")
    public SendMessageResponse send(@PathVariable Long id, @Valid @RequestBody SendMessageRequest request) {
        return conversationService.send(id, request.content());
    }

    @PostMapping(value = "/{id}/messages/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter sendStream(@PathVariable Long id, @Valid @RequestBody SendMessageRequest request) {
        return conversationService.sendStream(id, request.content());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        conversationService.delete(id);
    }
}
