package com.fiat.spring_ai_learning.controller;

import com.fiat.spring_ai_learning.dto.ChatRequest;
import org.springframework.http.HttpStatus;
import org.springframework.util.StringUtils;
import org.springframework.web.server.ResponseStatusException;

public final class ChatRequestValidation {

    private ChatRequestValidation() {
    }

    public static String message(String message) {
        return text("message", message, ChatRequest.MAX_MESSAGE_LENGTH);
    }

    static String text(String field, String value, int maxLength) {
        if (value != null && value.length() > maxLength) {
            throw invalid(field + " must be at most " + maxLength + " characters.");
        }
        if (!StringUtils.hasText(value)) {
            throw invalid(field + " must contain non-whitespace text.");
        }
        return value;
    }

    static ResponseStatusException invalid(String detail) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, detail);
    }
}
