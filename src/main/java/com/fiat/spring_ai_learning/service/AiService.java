package com.fiat.spring_ai_learning.service;

import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.dto.TokenUsage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.EmptyUsage;
import org.springframework.ai.chat.metadata.Usage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.util.StringUtils;

public final class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);
    private static final Pattern LOGGABLE_MODEL = Pattern.compile("[a-zA-Z0-9._:/-]{1,128}");

    private final ChatClient chatClient;

    public AiService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    public String chat(String message) {
        long start = System.nanoTime();
        try {
            String answer = textOrNull(chatClient.prompt().user(message).call().content());
            log.info("Chat status={} latencyMs={}", answer == null ? "no_content" : "completed", elapsedMs(start));
            return answer;
        } catch (RuntimeException ex) {
            logFailure("chat", start);
            throw ex;
        }
    }

    public ChatMetadataResult chatWithMetadata(String message) {
        long start = System.nanoTime();
        try {
            ChatResponse response = chatClient.prompt().user(message).call().chatResponse();
            long latencyMs = elapsedMs(start);
            Generation generation = response == null ? null : response.getResult();
            ChatResponseMetadata metadata = response == null ? null : response.getMetadata();

            String answer = generation == null || generation.getOutput() == null
                    ? null : textOrNull(generation.getOutput().getText());
            String finishReason = generation == null || generation.getMetadata() == null
                    ? null : textOrNull(generation.getMetadata().getFinishReason());
            String model = metadata == null ? null : textOrNull(metadata.getModel());
            TokenUsage usage = metadata == null ? null : tokenUsage(metadata.getUsage());

            log.info("Chat metadata status={} latencyMs={} model={} usage={}", answer == null ? "no_content" : "completed",
                    latencyMs, model != null && LOGGABLE_MODEL.matcher(model).matches() ? model : null, usage);
            return new ChatMetadataResult(answer, model, usage, finishReason, latencyMs);
        } catch (RuntimeException ex) {
            logFailure("chat_metadata", start);
            throw ex;
        }
    }

    private static TokenUsage tokenUsage(Usage usage) {
        // Spring AI uses EmptyUsage when the provider omits usage.
        return usage == null || usage instanceof EmptyUsage ? null
                : new TokenUsage(usage.getPromptTokens(), usage.getCompletionTokens(), usage.getTotalTokens());
    }

    private static String textOrNull(String value) {
        return StringUtils.hasText(value) ? value : null;
    }

    private static long elapsedMs(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    private static void logFailure(String operation, long start) {
        log.info("Chat operation={} status=failed latencyMs={}", operation, elapsedMs(start));
    }
}
