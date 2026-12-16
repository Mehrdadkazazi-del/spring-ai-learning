package com.fiat.spring_ai_learning;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "LLM_BASE_URL=https://example.invalid/gateway/v1",
        "LLM_API_KEY=test-key-not-a-secret",
        "LLM_MODEL=requested-model",
        "spring.ai.openai.max-retries=0",
        "spring.ai.openai.chat.temperature=0.65",
        "spring.ai.openai.chat.top-p=0.85",
        "spring.ai.openai.chat.max-completion-tokens=175"
})
@ActiveProfiles({"dev", "openai"})
@Import(ChatEndpointsTests.FakeProviderConfig.class)
class PromptLabEndpointsTests {

    private static final String REQUEST = """
            {"message":"Explain replication."}
            """;

    @Autowired
    private WebApplicationContext context;
    @Autowired
    private ChatEndpointsTests.ProviderStub provider;
    @Autowired
    private ObjectMapper json;
    @Autowired
    private ChatModel chatModel;
    @Autowired
    @Qualifier("fiatChatClient")
    private ChatClient fiatChatClient;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        provider.reset();
    }

    @Test
    void directAndFluentEndpointsSendTheSameDefaultSystemAndUserMessages() throws Exception {
        for (String endpoint : new String[]{"chat-model", "chat-client"}) {
            lab(endpoint, REQUEST).andExpect(status().isOk())
                    .andExpect(jsonPath("$.model").value("returned-model"))
                    .andExpect(jsonPath("$.usage.totalTokens").value(21))
                    .andExpect(jsonPath("$.finishReason").value("STOP"));
        }

        assertThat(provider.capturedRequests()).hasSize(2);
        JsonNode messages = body(0).path("messages");
        assertThat(messages).isEqualTo(body(1).path("messages"));
        assertThat(messages.size()).isEqualTo(2);
        assertThat(messages.at("/0/content").asString()).startsWith("You are Fiat's AI assistant.");
        assertThat(messages.at("/1/content").asString()).isEqualTo("Explain replication.");
    }

    @Test
    void explicitPromptAddsASystemMessageWhereFluentSystemOverridesTheDefault() throws Exception {
        fiatChatClient.prompt(new Prompt(new SystemMessage("Embedded system")))
                .call().chatResponse();
        lab("roles", """
                {"role":"JAVA_MENTOR","message":"Explain interfaces."}
                """).andExpect(status().isOk());

        assertThat(body(0).at("/messages/0/content").asString()).startsWith("You are Fiat's AI assistant.");
        assertThat(body(0).at("/messages/1/content").asString()).isEqualTo("Embedded system");
        assertThat(body(1).path("messages").size()).isEqualTo(2);
        assertThat(body(1).at("/messages/0/content").asString()).startsWith("You are a Java mentor.");
    }

    @Test
    void previewUsesOnlyTheEducationalPromptAndMakesZeroProviderCalls() throws Exception {
        lab("preview", """
                {"role":"DATABASE_EXPERT","message":"Explain indexes."}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content").value(containsString("database expert")))
                .andExpect(content().string(not(containsString("You are Fiat's AI assistant."))));

        assertThat(provider.capturedRequests()).isEmpty();
    }

    @Test
    void runtimeOptionsPreserveModelAndOmittedDefaultsWithoutLeaking() throws Exception {
        lab("options", """
                {"message":"Explain replication.","temperature":0.0,"maxTokens":300,"topP":0.9}
                """).andExpect(status().isOk());
        lab("options", """
                {"message":"Explain replication.","temperature":1.1}
                """).andExpect(status().isOk());
        lab("options", REQUEST).andExpect(status().isOk());

        assertThat(provider.capturedRequests()).hasSize(3);
        assertOptions(body(0), 0.0, 0.9, 300);
        assertOptions(body(1), 1.1, 0.85, 175);
        assertOptions(body(2), 0.65, 0.85, 175);
    }

    @Test
    void directRuntimeOptionsReplaceDefaultsUnlessCopiedFromTheModel() throws Exception {
        var standaloneOptions = OpenAiChatOptions.builder().model("requested-model").temperature(0.2).build();
        chatModel.call(new Prompt("Replacement options", standaloneOptions));

        var copiedOptions = ((OpenAiChatOptions) chatModel.getOptions()).mutate().temperature(0.2).build();
        chatModel.call(new Prompt("Copied options", copiedOptions));
        fiatChatClient.prompt().user("Portable delta").options(ChatOptions.builder().temperature(0.2))
                .call().chatResponse();

        assertThat(provider.capturedRequests()).hasSize(3);
        assertThat(body(0).has("top_p")).isFalse();
        assertThat(body(0).has("max_completion_tokens")).isFalse();
        assertOptions(body(1), 0.2, 0.85, 175);
        assertOptions(body(2), 0.2, 0.85, 175);
    }

    @Test
    void templateAndFewShotRequestsReachTheProviderWithExpectedMessages() throws Exception {
        lab("template", """
                {"concept":"Database Index","experience":"INTERMEDIATE","language":"Persian"}
                """).andExpect(status().isOk());
        lab("few-shot", """
                {"message":"چند برداشت موفق امروز داشتیم؟"}
                """).andExpect(status().isOk());

        assertThat(provider.capturedRequests()).hasSize(2);
        assertThat(body(0).at("/messages/1/content").asString()).contains("Explain Database Index", "Persian");
        JsonNode fewShotMessages = body(1).path("messages");
        assertThat(fewShotMessages.valueStream().map(item -> item.path("role").asString()).toList())
                .containsExactly("system", "user", "assistant", "user", "assistant", "user");
        assertThat(fewShotMessages.at("/2/content").asString()).isEqualTo("TRANSACTION_STATISTICS");
        assertThat(fewShotMessages.at("/4/content").asString()).isEqualTo("BUSINESS_RULES");
    }

    @Test
    void invalidLabRequestsDoNotReachTheProvider() throws Exception {
        for (var example : Map.ofEntries(
                Map.entry("chat-model", new String[]{"{", "{}", "{\"message\":null}", "{\"message\":\"  \"}",
                        json.writeValueAsString(Map.of("message", "x".repeat(10_001)))}),
                Map.entry("roles", new String[]{"{\"role\":\"ADMIN\",\"message\":\"hello\"}"}),
                Map.entry("preview", new String[]{"{\"message\":\"hello\"}"}),
                Map.entry("template", new String[]{
                        "{\"concept\":\"Index\",\"experience\":\"BEGINNER\"}",
                        "{\"concept\":\"Index\",\"experience\":\"OTHER\",\"language\":\"English\"}"}),
                Map.entry("options", new String[]{
                        "{\"message\":\"hello\",\"temperature\":2.1}",
                        "{\"message\":\"hello\",\"temperature\":\"NaN\"}",
                        "{\"message\":\"hello\",\"topP\":0}",
                        "{\"message\":\"hello\",\"topP\":1.1}",
                        "{\"message\":\"hello\",\"maxTokens\":0}",
                        "{\"message\":\"hello\",\"maxTokens\":1.5}",
                        "{\"message\":\"hello\",\"maxTokens\":2049}"})).entrySet()) {
            for (String invalid : example.getValue()) {
                lab(example.getKey(), invalid).andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));
            }
        }
        assertThat(provider.capturedRequests()).isEmpty();
    }

    @Test
    void upstreamFailuresUseTheSharedSanitizedAdvice() throws Exception {
        provider.respond(401, """
                {"error":{"message":"private diagnostic","type":"provider_error","code":null,"param":null}}
                """);
        lab("chat-model", REQUEST).andExpect(status().isBadGateway())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().string(not(containsString("private diagnostic"))));
        assertThat(provider.capturedRequests()).hasSize(1);
    }

    private ResultActions lab(String endpoint, String body) throws Exception {
        return mvc.perform(post("/api/v1/ai/lab/" + endpoint).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private JsonNode body(int index) {
        return json.readTree(provider.capturedRequests().get(index).body());
    }

    private static void assertOptions(JsonNode body, double temperature, double topP, int maxTokens) {
        assertThat(body.path("model").asString()).isEqualTo("requested-model");
        assertThat(body.path("temperature").asDouble()).isEqualTo(temperature);
        assertThat(body.path("top_p").asDouble()).isEqualTo(topP);
        assertThat(body.path("max_completion_tokens").asInt()).isEqualTo(maxTokens);
        assertThat(body.has("max_tokens")).isFalse();
    }
}
