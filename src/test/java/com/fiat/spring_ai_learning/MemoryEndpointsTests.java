package com.fiat.spring_ai_learning;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "LLM_BASE_URL=https://example.invalid/gateway/v1",
        "LLM_API_KEY=test-key-not-a-secret",
        "LLM_MODEL=requested-model",
        "spring.ai.openai.max-retries=0"
})
@ActiveProfiles({"dev", "openai"})
@Import(ChatEndpointsTests.FakeProviderConfig.class)
class MemoryEndpointsTests {

    private static final String ROOT = "/api/v1/ai/memory";
    private static final String HISTORY = ROOT + "/history/{conversationId}";

    @Autowired private WebApplicationContext context;
    @Autowired private ChatEndpointsTests.ProviderStub provider;
    @Autowired private ObjectMapper json;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        provider.reset();
    }

    @Test
    void sameIdCarriesHistoryWhileAnotherIdAndPlainChatAreStateless() throws Exception {
        reply("Nice to meet you, Mehrdad.");
        chat("conversation-A", "My name is Mehrdad.").andExpect(status().isOk())
                .andExpect(jsonPath("$.conversationId").value("conversation-A"))
                .andExpect(jsonPath("$.answer").value("Nice to meet you, Mehrdad."))
                .andExpect(jsonPath("$.model").value("returned-model"))
                .andExpect(jsonPath("$.usage.totalTokens").value(20));
        assertThat(messages(0)).containsExactly(user("My name is Mehrdad."));

        reply("Your name is Mehrdad.");
        chat("conversation-A", "What is my name?").andExpect(status().isOk());
        assertThat(messages(1)).containsExactly(user("My name is Mehrdad."),
                assistant("Nice to meet you, Mehrdad."), user("What is my name?"));

        reply("I do not know.");
        chat("conversation-B", "What is my name?").andExpect(status().isOk());
        assertThat(messages(2)).containsExactly(user("What is my name?"));

        mvc.perform(post("/api/v1/ai/chat").contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"What is my name?\"}")).andExpect(status().isOk());
        assertThat(messages(3)).containsExactly(user("What is my name?"));

        mvc.perform(get(HISTORY, "conversation-A")).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(4))
                .andExpect(jsonPath("$.messages[0].role").value("user"))
                .andExpect(jsonPath("$.messages[0].text").value("My name is Mehrdad."))
                .andExpect(jsonPath("$.messages[1].role").value("assistant"))
                .andExpect(jsonPath("$.messages[3].text").value("Your name is Mehrdad."));
        mvc.perform(get(HISTORY, "conversation-B")).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2));
        assertThat(provider.capturedRequests()).hasSize(4);
    }

    @Test
    void recentPromptWindowLeavesAllStoredMessagesVisible() throws Exception {
        String id = "window";
        for (int turn = 1; turn <= 3; turn++) {
            reply("Answer " + turn);
            chat(id, "Question " + turn).andExpect(status().isOk());
        }
        assertThat(messages(2)).containsExactly(user("Question 2"), assistant("Answer 2"), user("Question 3"));
        mvc.perform(get(HISTORY, id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(6))
                .andExpect(jsonPath("$.messages[0].text").value("Question 1"))
                .andExpect(jsonPath("$.messages[5].text").value("Answer 3"));
        assertThat(provider.capturedRequests()).hasSize(3);
    }

    @Test
    void deletionResetsOnlyTheSelectedSession() throws Exception {
        reply("Acknowledged.");
        chat("remove", "Remember this.").andExpect(status().isOk());
        chat("keep", "Keep this.").andExpect(status().isOk());

        mvc.perform(delete(HISTORY, "remove")).andExpect(status().isNoContent());
        mvc.perform(delete(HISTORY, "remove")).andExpect(status().isNoContent());
        mvc.perform(get(HISTORY, "remove")).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages").isEmpty());
        mvc.perform(get(HISTORY, "keep")).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].text").value("Keep this."));
        assertThat(provider.capturedRequests()).hasSize(2);

        chat("remove", "Start over.").andExpect(status().isOk());
        assertThat(messages(2)).containsExactly(user("Start over."));
        assertThat(provider.capturedRequests()).hasSize(3);
    }

    @Test
    void persianFollowUpReceivesEarlierTurnAndFiatSystemInstructions() throws Exception {
        String first = "می‌خواهم درباره برداشت‌های ناموفق دیروز صحبت کنیم.";
        String firstReply = "درباره برداشت‌های ناموفق صحبت می‌کنیم.";
        String second = "منظورم کدام وضعیت تراکنش بود؟";
        reply(firstReply);
        chat("fiat-demo", first).andExpect(status().isOk());
        reply("وضعیت ناموفق.");
        chat("fiat-demo", second).andExpect(status().isOk());
        assertThat(messages(1)).containsExactly(user(first), assistant(firstReply), user(second));
        assertThat(provider.capturedRequests()).hasSize(2);
    }

    @Test
    void invalidInputNeverCallsTheProvider() throws Exception {
        for (String invalid : List.of("", " ", "spaces here", "../outside", "a".repeat(65))) {
            chat(invalid, "Question?").andExpect(status().isBadRequest());
        }
        chat("valid-id", " ").andExpect(status().isBadRequest());
        chat("valid-id", "a".repeat(10_001)).andExpect(status().isBadRequest());
        mvc.perform(post(ROOT + "/chat").contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Question?\"}")).andExpect(status().isBadRequest());
        mvc.perform(post(ROOT + "/chat").contentType(MediaType.APPLICATION_JSON)
                .content("{\"conversationId\":123,\"message\":\"Question?\"}")).andExpect(status().isBadRequest());
        mvc.perform(get(HISTORY, "bad id")).andExpect(status().isBadRequest());
        mvc.perform(delete(HISTORY, "bad id")).andExpect(status().isBadRequest());
        assertThat(provider.capturedRequests()).isEmpty();
    }

    @Test
    void providerFailureLeavesTheUserMessageAndWindowKeepsEarlierTurnWhole() throws Exception {
        reply("First answer.");
        chat("failed-call", "First question.").andExpect(status().isOk());
        provider.respond(400, "{\"error\":{\"message\":\"PRIVATE_PROVIDER_DIAGNOSTIC\"}}");
        chat("failed-call", "Unanswered question.").andExpect(status().isBadGateway())
                .andExpect(content().string(not(containsString("PRIVATE_PROVIDER_DIAGNOSTIC"))));
        mvc.perform(get(HISTORY, "failed-call")).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(3))
                .andExpect(jsonPath("$.messages[2].role").value("user"))
                .andExpect(jsonPath("$.messages[2].text").value("Unanswered question."));
        reply("I can answer now.");
        chat("failed-call", "Follow up.").andExpect(status().isOk());
        assertThat(messages(2)).containsExactly(user("First question."), assistant("First answer."),
                user("Unanswered question."), user("Follow up."));
        assertThat(provider.capturedRequests()).hasSize(3);
    }

    private ResultActions chat(String id, String message) throws Exception {
        return mvc.perform(post(ROOT + "/chat").contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("conversationId", id, "message", message))));
    }

    private void reply(String text) {
        var response = json.createObjectNode().put("id", "test-completion").put("object", "chat.completion")
                .put("created", 1700000000).put("model", "returned-model");
        var choice = response.putArray("choices").addObject().put("index", 0).put("finish_reason", "stop");
        choice.putObject("message").put("role", "assistant").put("content", text);
        response.putObject("usage").put("prompt_tokens", 12).put("completion_tokens", 8).put("total_tokens", 20);
        provider.respond(200, response.toString());
    }

    private List<SentMessage> messages(int requestIndex) {
        var request = provider.capturedRequests().get(requestIndex);
        assertThat(request.path()).isEqualTo("/gateway/v1/chat/completions");
        var sent = json.readTree(request.body()).path("messages");
        assertThat(sent.get(0).path("role").asString()).isEqualTo("system");
        assertThat(sent.get(0).path("content").asString()).contains("Never fabricate financial data.");
        List<SentMessage> conversation = new ArrayList<>();
        sent.forEach(message -> conversation.add(new SentMessage(message.path("role").asString(),
                message.path("content").asString())));
        return conversation.subList(1, conversation.size());
    }

    private static SentMessage user(String text) {
        return new SentMessage("user", text);
    }

    private static SentMessage assistant(String text) {
        return new SentMessage("assistant", text);
    }

    private record SentMessage(String role, String text) {
    }
}
