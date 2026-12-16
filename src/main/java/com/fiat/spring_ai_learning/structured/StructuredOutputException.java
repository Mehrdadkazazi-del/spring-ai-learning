package com.fiat.spring_ai_learning.structured;

import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Validation;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

final class StructuredOutputException extends ResponseStatusException {

    private StructuredOutputException(HttpStatus status, String code, String detail) {
        super(status, detail);
        getBody().setProperty("code", code);
    }

    static StructuredOutputException badRequest(String code, String detail) {
        return new StructuredOutputException(HttpStatus.BAD_REQUEST, code, detail);
    }

    static StructuredOutputException unavailable() {
        return new StructuredOutputException(HttpStatus.SERVICE_UNAVAILABLE, "INFERENCE_DISABLED", "AI chat is disabled.");
    }

    static StructuredOutputException upstream(String code, String detail) {
        return new StructuredOutputException(HttpStatus.BAD_GATEWAY, code, detail);
    }

    static StructuredOutputException invalidOutput(Validation report) {
        var failure = upstream("OUTPUT_VALIDATION_FAILED", "The model output failed validation.");
        failure.getBody().setProperty("validation", report);
        return failure;
    }
}
