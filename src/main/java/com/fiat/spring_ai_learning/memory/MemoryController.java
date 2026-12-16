package com.fiat.spring_ai_learning.memory;

import java.util.List;
import java.util.regex.Pattern;

import com.fiat.spring_ai_learning.controller.ChatRequestValidation;
import com.fiat.spring_ai_learning.dto.TokenUsage;
import com.fiat.spring_ai_learning.memory.MemoryService.HistoryMessage;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/ai/memory")
public class MemoryController {

    private static final Pattern CONVERSATION_ID = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,63}");

    private final MemoryService memory;

    MemoryController(MemoryService memory) {
        this.memory = memory;
    }

    @PostMapping("/chat")
    ChatResult chat(@RequestBody ChatRequest request) {
        JsonNode suppliedId = request.conversationId();
        String id = validateId(suppliedId != null && suppliedId.isString() ? suppliedId.asString() : null);
        String message = ChatRequestValidation.message(request.message());
        var result = memory.chat(id, message);
        return new ChatResult(id, result.answer(), result.model(), result.usage(), result.finishReason(), result.latencyMs());
    }

    @GetMapping("/history/{conversationId}")
    HistoryResult history(@PathVariable String conversationId) {
        String id = validateId(conversationId);
        return new HistoryResult(id, memory.history(id));
    }

    @DeleteMapping("/history/{conversationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable String conversationId) {
        memory.delete(validateId(conversationId));
    }

    private static String validateId(String value) {
        if (value == null || !CONVERSATION_ID.matcher(value).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "conversationId must start with an ASCII letter or digit and use at most 64 letters, digits, hyphens or underscores.");
        }
        return value;
    }

    record ChatRequest(JsonNode conversationId, String message) {
    }

    record ChatResult(String conversationId, String answer, String model, TokenUsage usage,
                      String finishReason, long latencyMs) {
    }

    record HistoryResult(String conversationId, List<HistoryMessage> messages) {
    }
}
