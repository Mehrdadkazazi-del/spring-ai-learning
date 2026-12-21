package com.fiat.spring_ai_learning;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.jdbc.JdbcSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@EnabledIfSystemProperty(named = "postgres.memory.tests", matches = "true")
@SpringBootTest(properties = {
        "LLM_BASE_URL=https://example.invalid/gateway/v1",
        "LLM_API_KEY=test-key-not-a-secret",
        "LLM_MODEL=requested-model"
})
@ActiveProfiles({"dev", "openai", "postgres-memory"})
@Import(ChatEndpointsTests.FakeProviderConfig.class)
class PostgresMemoryTests {

    private static final String CHAT = "/api/v1/ai/memory/chat";
    private static final String HISTORY = "/api/v1/ai/memory/history/{conversationId}";
    private static final String STUB_ANSWER = "Spring AI connects applications to models.";

    @Autowired private WebApplicationContext context;
    @Autowired private SessionService sessions;
    @Autowired private ChatEndpointsTests.ProviderStub provider;
    @Autowired private ObjectMapper json;
    @Value("${MEMORY_DB_URL:jdbc:postgresql://127.0.0.1:5433/spring_ai_learning}") private String url;
    @Value("${MEMORY_DB_USER}") private String username;
    @Value("${MEMORY_DB_PASSWORD}") private String password;

    @Test
    void persistsAcrossRepositoryAndServiceCreationAndCascadesDeletion() throws Exception {
        assertThat(context.getBeansOfType(SessionRepository.class).values())
                .singleElement().isInstanceOf(JdbcSessionRepository.class);
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(url, username, password));
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        provider.reset();
        String id = "test-" + UUID.randomUUID();
        String other = id + "-other";

        try {
            for (String message : List.of("First question", "Second question")) {
                mvc.perform(post(CHAT).contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("conversationId", id, "message", message))))
                        .andExpect(status().isOk());
            }

            try (var offline = new SpringApplicationBuilder(SpringAiLearningApplication.class)
                    .web(WebApplicationType.NONE).run("--spring.profiles.active=dev,postgres-memory")) {
                assertThat(offline.getBeansOfType(ChatModel.class)).isEmpty();
                assertThat(offline.getBeansOfType(SessionRepository.class).values())
                        .singleElement().isInstanceOf(JdbcSessionRepository.class);
                assertThat(offline.getBean(SessionRepository.class))
                        .isNotSameAs(context.getBean(SessionRepository.class));
                var recreated = offline.getBean(SessionService.class);
                assertThat(recreated).isNotSameAs(sessions);
                assertThat(recreated.getEvents(id, EventFilter.lastN(4)))
                        .extracting(event -> event.getMessage().getText())
                        .containsExactly("First question", STUB_ANSWER, "Second question", STUB_ANSWER);
            }

            mvc.perform(post(CHAT).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("conversationId", other, "message", "Other session"))))
                    .andExpect(status().isOk());
            mvc.perform(post(CHAT).contentType(MediaType.APPLICATION_JSON)
                    .content(json.writeValueAsString(Map.of("conversationId", id, "message", "Third question"))))
                    .andExpect(status().isOk());
            assertThat(conversationMessages(2)).containsExactly("Other session");
            assertThat(conversationMessages(3)).containsExactly("Second question", STUB_ANSWER, "Third question");

            mvc.perform(get(HISTORY, id)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.messages.length()").value(6))
                    .andExpect(jsonPath("$.messages[0].text").value("First question"));
            int storedEvents = jdbc.queryForObject(
                    "SELECT count(*) FROM ai_session_event WHERE session_id = ?", Integer.class, id);
            assertThat(storedEvents).isGreaterThanOrEqualTo(6);

            mvc.perform(delete(HISTORY, id)).andExpect(status().isNoContent());
            mvc.perform(get(HISTORY, id)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.messages").isEmpty());
            assertThat(jdbc.queryForObject("SELECT count(*) FROM ai_session WHERE id = ?", Integer.class, id))
                    .isZero();
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM ai_session_event WHERE session_id = ?", Integer.class, id)).isZero();
            mvc.perform(get(HISTORY, other)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.messages[0].text").value("Other session"));
        } finally {
            sessions.delete(id);
            sessions.delete(other);
        }
    }

    private List<String> conversationMessages(int requestIndex) {
        var messages = json.readTree(provider.capturedRequests().get(requestIndex).body()).path("messages");
        List<String> conversation = new ArrayList<>();
        for (var message : messages) {
            if (!"system".equals(message.path("role").asString())) {
                conversation.add(message.path("content").asString());
            }
        }
        return conversation;
    }
}
