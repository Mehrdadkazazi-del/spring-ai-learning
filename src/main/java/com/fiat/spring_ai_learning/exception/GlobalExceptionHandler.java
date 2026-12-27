package com.fiat.spring_ai_learning.exception;

import java.io.InterruptedIOException;

import com.fiat.spring_ai_learning.controller.ChatController;
import com.fiat.spring_ai_learning.controller.PromptEngineeringController;
import com.fiat.spring_ai_learning.controller.PromptLabController;
import com.fiat.spring_ai_learning.embedding.EmbeddingController;
import com.fiat.spring_ai_learning.etl.DocumentEtlController;
import com.fiat.spring_ai_learning.memory.MemoryController;
import com.fiat.spring_ai_learning.rag.RagController;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagController;
import com.fiat.spring_ai_learning.rag.advisor.RagAdvisorController;
import com.fiat.spring_ai_learning.structured.StructuredOutputController;
import com.openai.errors.OpenAIException;
import com.openai.errors.OpenAIIoException;
import com.openai.errors.OpenAIServiceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@RestControllerAdvice(assignableTypes = {ChatController.class, PromptLabController.class,
        PromptEngineeringController.class, StructuredOutputController.class, MemoryController.class,
        EmbeddingController.class, DocumentEtlController.class, RagController.class, RagAdvisorController.class,
        AdvancedRagController.class})
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadableRequest() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Send a JSON body containing a message.");
    }

    @ExceptionHandler(ResponseStatusException.class)
    ProblemDetail requestRejected(ResponseStatusException exception) {
        return exception.getBody();
    }

    @ExceptionHandler(OpenAIException.class)
    ProblemDetail providerFailure(OpenAIException exception) {
        int upstreamStatus = exception instanceof OpenAIServiceException serviceException
                ? serviceException.statusCode() : 0;
        log.warn("AI provider failure type={} upstreamStatus={}", exception.getClass().getSimpleName(), upstreamStatus);

        if (upstreamStatus == 408 || upstreamStatus == 504
                || (exception instanceof OpenAIIoException
                && NestedExceptionUtils.getMostSpecificCause(exception) instanceof InterruptedIOException)) {
            return ProblemDetail.forStatusAndDetail(HttpStatus.GATEWAY_TIMEOUT, "The AI provider timed out.");
        }
        return switch (upstreamStatus) {
            case 401, 403 -> ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                    "The AI provider rejected the application's credentials or permissions.");
            case 429 -> ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                    "The AI provider is rate limiting requests. Try again later.");
            case 503 -> ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                    "The AI provider is temporarily unavailable.");
            default -> ProblemDetail.forStatusAndDetail(HttpStatus.BAD_GATEWAY,
                    "The AI provider could not complete the request.");
        };
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpectedFailure(Exception exception) {
        if (exception instanceof ErrorResponse error && error.getStatusCode().is4xxClientError()) {
            return ProblemDetail.forStatusAndDetail(error.getStatusCode(), "The request could not be processed.");
        }
        log.error("Unexpected AI failure type={}", exception.getClass().getSimpleName());
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
    }
}
