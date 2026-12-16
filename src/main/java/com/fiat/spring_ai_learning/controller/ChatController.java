package com.fiat.spring_ai_learning.controller;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.dto.ChatRequest;
import com.fiat.spring_ai_learning.dto.ChatResult;
import com.fiat.spring_ai_learning.service.AiService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping(path = "/api/v1/ai", produces = MediaType.APPLICATION_JSON_VALUE)
public class ChatController {

    private final ObjectProvider<AiService> aiService;

    public ChatController(ObjectProvider<AiService> aiService) {
        this.aiService = aiService;
    }

    @PostMapping(path = "/chat", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ChatResult chat(@RequestBody ChatRequest request) {
        String message = ChatRequestValidation.message(request.message());
        return new ChatResult(requireService().chat(message));
    }

    @PostMapping(path = "/chat/metadata", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ChatMetadataResult chatWithMetadata(@RequestBody ChatRequest request) {
        String message = ChatRequestValidation.message(request.message());
        return requireService().chatWithMetadata(message);
    }

    private AiService requireService() {
        AiService service = aiService.getIfAvailable();
        if (service == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI chat is disabled.");
        }
        return service;
    }
}
