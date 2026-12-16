package com.fiat.spring_ai_learning.service;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.dto.TokenUsage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.util.StringUtils;

public final class ChatResponses {

    private static final Logger log = LoggerFactory.getLogger(ChatResponses.class);
    private static final Pattern LOGGABLE_MODEL = Pattern.compile("[a-zA-Z0-9._:/-]{1,128}");

    private ChatResponses() {
    }

    public static ChatMetadataResult measure(String operation, Supplier<ChatResponse> call) {
        long start = System.nanoTime();
        try {
            return describe(operation, call.get(), start);
        } catch (RuntimeException ex) {
            logFailure(operation, start);
            throw ex;
        }
    }

    public static ChatMetadataResult describe(String operation, ChatResponse response, long start) {
        long latencyMs = elapsedMs(start);
        Generation generation = response == null ? null : response.getResult();
        ChatResponseMetadata metadata = response == null ? null : response.getMetadata();

        String answer = generation == null || generation.getOutput() == null
                ? null : textOrNull(generation.getOutput().getText());
        String finishReason = generation == null || generation.getMetadata() == null
                ? null : textOrNull(generation.getMetadata().getFinishReason());
        String model = metadata == null ? null : textOrNull(metadata.getModel());
        TokenUsage usage = metadata == null ? null : tokenUsage(metadata.getUsage());

        log.info("Chat operation={} status={} latencyMs={} model={} usage={}", operation,
                answer == null ? "no_content" : "completed",
                latencyMs, model != null && LOGGABLE_MODEL.matcher(model).matches() ? model : null, usage);
        return new ChatMetadataResult(answer, model, usage, finishReason, latencyMs);
    }

    private static TokenUsage tokenUsage(Usage usage) {
        // Spring AI uses EmptyUsage when the provider omits usage.
        return usage == null || usage instanceof EmptyUsage ? null
                : new TokenUsage(usage.getPromptTokens(), usage.getCompletionTokens(), usage.getTotalTokens());
    }

    static String textOrNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    static long elapsedMs(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    static void logFailure(String operation, long start) {
        log.info("Chat operation={} status=failed latencyMs={}", operation, elapsedMs(start));
    }
}
