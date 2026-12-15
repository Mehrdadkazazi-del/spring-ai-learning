package com.fiat.spring_ai_learning.service;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import static org.assertj.core.api.Assertions.assertThat;

class AiServiceTests {

    @Test
    void basicChatUsesOneModelCallAndReturnsTheText() {
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<Prompt> sentPrompt = new AtomicReference<>();
        ChatClient client = ChatClient.builder(prompt -> {
            calls.incrementAndGet();
            sentPrompt.set(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage("Answer"))));
        }).build();

        assertThat(new AiService(client).chat("Question")).isEqualTo("Answer");
        assertThat(calls.get()).isEqualTo(1);
        assertThat(sentPrompt.get().getUserMessage().getText()).isEqualTo("Question");
    }

    @Test
    void missingGenerationsDoNotInventMetadata() {
        var client = ChatClient.builder(prompt -> new ChatResponse(List.of())).build();

        assertNoContentOrMetadata(new AiService(client).chatWithMetadata("Question"));
    }

    @Test
    void nullResponseDoesNotInventMetadata() {
        var client = ChatClient.builder(prompt -> null).build();

        assertNoContentOrMetadata(new AiService(client).chatWithMetadata("Question"));
        assertThat(new AiService(client).chat("Question")).isNull();
    }

    private static void assertNoContentOrMetadata(ChatMetadataResult result) {
        assertThat(result.answer()).isNull();
        assertThat(result.model()).isNull();
        assertThat(result.usage()).isNull();
        assertThat(result.finishReason()).isNull();
        assertThat(result.latencyMs()).isNotNegative();
    }
}
