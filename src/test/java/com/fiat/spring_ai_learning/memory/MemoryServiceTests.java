package com.fiat.spring_ai_learning.memory;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class MemoryServiceTests {

    @Test
    void inFlightChatPreventsSameIdMutationWhileOtherIdsAndReadsCanProceed() throws Exception {
        var config = new MemoryConfig();
        var sessions = config.sessionService(config.sessionRepository());
        var enteredModel = new CountDownLatch(1);
        var releaseModel = new CountDownLatch(1);
        var client = config.memoryChatClient(ChatClient.builder(prompt -> {
            if (prompt.getUserMessage().getText().equals("Wait for release")) {
                enteredModel.countDown();
                await(releaseModel);
            }
            return new ChatResponse(List.of(new Generation(new AssistantMessage("Answer"))));
        }), sessions);
        var beans = new StaticListableBeanFactory(Map.of("memoryChatClient", client));
        var memory = new MemoryService(sessions, beans.getBeanProvider(ChatClient.class));

        try (var executor = Executors.newSingleThreadExecutor()) {
            var pending = executor.submit(() -> memory.chat("busy", "Wait for release"));
            try {
                await(enteredModel);
                assertThat(memory.history("busy")).containsExactly(new MemoryService.HistoryMessage("user", "Wait for release"));
                assertThatExceptionOfType(ResponseStatusException.class)
                        .isThrownBy(() -> memory.chat("busy", "Overlapping chat"))
                        .extracting(ResponseStatusException::getStatusCode).isEqualTo(HttpStatus.CONFLICT);
                assertThatExceptionOfType(ResponseStatusException.class)
                        .isThrownBy(() -> memory.delete("busy"))
                        .extracting(ResponseStatusException::getStatusCode).isEqualTo(HttpStatus.CONFLICT);
                assertThat(memory.chat("other", "Independent chat").answer()).isEqualTo("Answer");
            } finally {
                releaseModel.countDown();
            }
            assertThat(pending.get(5, TimeUnit.SECONDS).answer()).isEqualTo("Answer");
        }

        memory.delete("busy");
        assertThat(memory.history("busy")).isEmpty();
        assertThat(memory.history("other")).hasSize(2);
    }

    private static void await(CountDownLatch latch) {
        try {
            assertThat(latch.await(5, TimeUnit.SECONDS)).isTrue();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AssertionError(ex);
        }
    }
}
