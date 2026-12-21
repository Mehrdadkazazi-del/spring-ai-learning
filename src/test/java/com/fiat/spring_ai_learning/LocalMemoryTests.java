package com.fiat.spring_ai_learning;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.CreateSessionRequest;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"LLM_API_KEY=", "LLM_BASE_URL=", "LLM_MODEL="})
@ActiveProfiles("dev")
class LocalMemoryTests {

    @Autowired private WebApplicationContext context;
    @Autowired private SessionService sessions;

    @Test
    void devSelectsOnlyTheInMemoryRepository() {
        assertThat(context.getBeansOfType(SessionRepository.class).values())
                .singleElement().isInstanceOf(InMemorySessionRepository.class);
    }

    @Test
    void devCanReadAndDeleteLocalHistoryWithoutAModel() throws Exception {
        assertThat(context.getBeansOfType(ChatModel.class)).isEmpty();
        assertThat(context.containsBean("memoryChatClient")).isFalse();
        String id = "offline-session";
        sessions.create(CreateSessionRequest.builder().id(id).build());
        sessions.appendMessage(id, new UserMessage("Synthetic question."));
        sessions.appendMessage(id, new AssistantMessage("Synthetic answer."));
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        String history = "/api/v1/ai/memory/history/{conversationId}";

        mvc.perform(get(history, id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].text").value("Synthetic question."))
                .andExpect(jsonPath("$.messages[1].text").value("Synthetic answer."));
        mvc.perform(delete(history, id)).andExpect(status().isNoContent());
        mvc.perform(get(history, id)).andExpect(status().isOk()).andExpect(jsonPath("$.messages").isEmpty());
        mvc.perform(post("/api/v1/ai/memory/chat").contentType(MediaType.APPLICATION_JSON)
                .content("{\"conversationId\":\"offline-session\",\"message\":\"Question?\"}"))
                .andExpect(status().isServiceUnavailable());
        assertThat(sessions.findById(id)).isNull();
    }
}
