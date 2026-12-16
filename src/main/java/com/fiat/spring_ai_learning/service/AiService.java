package com.fiat.spring_ai_learning.service;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;

public final class AiService {

    private static final Logger log = LoggerFactory.getLogger(AiService.class);

    private final ChatClient chatClient;

    public AiService(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    public String chat(String message) {
        long start = System.nanoTime();
        try {
            String answer = ChatResponses.textOrNull(chatClient.prompt().user(message).call().content());
            log.info("Chat status={} latencyMs={}", answer == null ? "no_content" : "completed", ChatResponses.elapsedMs(start));
            return answer;
        } catch (RuntimeException ex) {
            ChatResponses.logFailure("chat", start);
            throw ex;
        }
    }

    public ChatMetadataResult chatWithMetadata(String message) {
        return ChatResponses.measure("chat_metadata",
                () -> chatClient.prompt().user(message).call().chatResponse());
    }
}
