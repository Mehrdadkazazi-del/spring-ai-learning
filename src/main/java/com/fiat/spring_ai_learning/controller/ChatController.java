package com.fiat.spring_ai_learning.controller;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.dto.ChatRequest;
import com.fiat.spring_ai_learning.dto.ChatResult;
import com.fiat.spring_ai_learning.service.AiService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.util.StringUtils;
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
        String message = validatedMessage(request);
        return new ChatResult(requireService().chat(message));
    }

    @PostMapping(path = "/chat/metadata", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ChatMetadataResult chatWithMetadata(@RequestBody ChatRequest request) {
        String message = validatedMessage(request);
        return requireService().chatWithMetadata(message);
    }

    private static String validatedMessage(ChatRequest request) {
        String message = request.message();
        if (message != null && message.length() > ChatRequest.MAX_MESSAGE_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "message must be at most " + ChatRequest.MAX_MESSAGE_LENGTH + " characters.");
        }
        if (!StringUtils.hasText(message)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "message must contain non-whitespace text.");
        }
        return message;
    }

    private AiService requireService() {
        AiService service = aiService.getIfAvailable();
        if (service == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI chat is disabled.");
        }
        return service;
    }
}
