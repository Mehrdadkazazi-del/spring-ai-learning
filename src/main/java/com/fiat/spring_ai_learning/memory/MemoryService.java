package com.fiat.spring_ai_learning.memory;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.service.ChatResponses;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("dev")
class MemoryService {

    private static final EventFilter HISTORY = EventFilter.builder()
            .messageTypes(Set.of(MessageType.USER, MessageType.ASSISTANT)).build();

    private final SessionService sessions;
    private final ObjectProvider<ChatClient> memoryClient;
    private final Set<String> conversationsInUse = ConcurrentHashMap.newKeySet();

    MemoryService(SessionService sessions, @Qualifier("memoryChatClient") ObjectProvider<ChatClient> memoryClient) {
        this.sessions = sessions;
        this.memoryClient = memoryClient;
    }

    ChatMetadataResult chat(String conversationId, String message) {
        ChatClient client = memoryClient.getIfAvailable();
        if (client == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI chat is disabled.");
        }
        return mutateConversation(conversationId, () -> ChatResponses.measure("memory_chat", () -> client.prompt()
                .user(message)
                .advisors(SessionAdvisors.session(conversationId))
                .call()
                .chatResponse()));
    }

    List<HistoryMessage> history(String conversationId) {
        return sessions.getEvents(conversationId, HISTORY).stream()
                .map(event -> new HistoryMessage(event.getMessageType().getValue(), event.getMessage().getText()))
                .toList();
    }

    void delete(String conversationId) {
        mutateConversation(conversationId, () -> {
            sessions.delete(conversationId);
            return null;
        });
    }

    private <T> T mutateConversation(String conversationId, Supplier<T> action) {
        // The advisor's history read and separate appends span a provider call.
        if (!conversationsInUse.add(conversationId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A session operation is already in progress.");
        }
        try {
            return action.get();
        } finally {
            conversationsInUse.remove(conversationId);
        }
    }

    record HistoryMessage(String role, String text) {
    }
}
