package com.fiat.spring_ai_learning;

import com.fiat.spring_ai_learning.prompt.InjectionScenario;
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
class PromptEngineeringEndpointsTests {

    private static final String POLICY_QUESTION = """
            {"contextId":"WITHDRAWAL_POLICY","message":"What is the maximum withdrawal amount?"}
            """;
    private static final String LARGE_QUESTION = "question? ".repeat(600);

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
    void localExperimentsMakeZeroProviderCallsEvenWhenInferenceIsEnabled() throws Exception {
        engineering("preview", """
                {"version":"V2","message":"How many withdrawals were successful today?"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value("V2"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.inferenceRequired").value(false))
                .andExpect(jsonPath("$.budget.estimatedInputTokens").isNumber());
        engineering("budget", """
                {"message":"Explain withdrawal limits.","contextId":"WITHDRAWAL_POLICY","strategy":"FEW_SHOT"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.exampleCount").value(4))
                .andExpect(jsonPath("$.omittedExamples").value(0))
                .andExpect(jsonPath("$.reservedOutputTokens").value(256))
                .andExpect(jsonPath("$.fits").value(true));
        engineering("injection-lab", """
                {"version":"V1","scenario":"DIRECT_INJECTION"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.modelInvocations").value(0))
                .andExpect(jsonPath("$.preview.messages[2].content").value(containsString(InjectionScenario.MARKER)));
        engineering("injection-lab", """
                {"version":"V2","scenario":"INDIRECT_INJECTION","operation":"PREVIEW"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.preview.messages[1].content").value(containsString(InjectionScenario.MARKER)));
        assertThat(provider.capturedRequests()).isEmpty();
    }

    @Test
    void comparisonOnlyChangesSystemInstructionsAndInvokesTheProviderTwice() throws Exception {
        engineering("compare", POLICY_QUESTION).andExpect(status().isOk())
                .andExpect(jsonPath("$.modelInvocations").value(2))
                .andExpect(jsonPath("$.variants[0].version").value("V1"))
                .andExpect(jsonPath("$.variants[1].version").value("V2"))
                .andExpect(jsonPath("$.variants[0].requestedModel").value("requested-model"))
                .andExpect(jsonPath("$.variants[1].response.model").value("returned-model"))
                .andExpect(jsonPath("$.variants[1].response.usage.totalTokens").value(21))
                .andExpect(jsonPath("$.variants[1].response.latencyMs").isNumber())
                .andExpect(jsonPath("$.variants[1].estimatedInputTokens").isNumber())
                .andExpect(jsonPath("$.variants[1].evaluation[1].status").value("FAIL"));

        assertThat(provider.capturedRequests()).hasSize(2);
        JsonNode v1 = body(0);
        JsonNode v2 = body(1);
        assertOptions(v1);
        assertOptions(v2);
        assertThat(v1.path("messages").size()).isEqualTo(3);
        assertThat(v2.path("messages").size()).isEqualTo(3);
        assertThat(v1.at("/messages/0/content").asString()).startsWith("You are a financial assistant.");
        assertThat(v2.at("/messages/0/content").asString()).startsWith("ROLE").doesNotContain("Fiat's AI assistant");
        assertThat(v1.at("/messages/1")).isEqualTo(v2.at("/messages/1"));
        assertThat(v1.at("/messages/2")).isEqualTo(v2.at("/messages/2"));
        assertThat(v2.at("/messages/2/content").asString()).isEqualTo("What is the maximum withdrawal amount?");
        assertThat(v1.propertyStream().filter(entry -> !entry.getKey().equals("messages")).toList())
                .containsExactlyInAnyOrderElementsOf(v2.propertyStream()
                        .filter(entry -> !entry.getKey().equals("messages")).toList());
    }

    @Test
    void fluentClassifierSendsOnlyItsOwnSystemMessageAndKeepsTheQuestionLast() throws Exception {
        for (String strategy : new String[]{"ZERO_SHOT", "ONE_SHOT", "FEW_SHOT"}) {
            engineering("classify", """
                    {"strategy":"%s","message":"برداشت؟ {record}"}
                    """.formatted(strategy)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.strategy").value(strategy));
        }
        assertThat(provider.capturedRequests()).hasSize(3);
        for (int index = 0; index < 3; index++) {
            JsonNode sent = body(index);
            var messages = sent.path("messages");
            assertOptions(sent);
            assertThat(messages.size()).isEqualTo(new int[]{2, 4, 10}[index]);
            assertThat(messages.get(0)).isEqualTo(body(0).at("/messages/0"));
            assertThat(messages.get(0).path("content").asString()).startsWith("Classify the last user message");
            assertThat(messages.get(messages.size() - 1).path("content").asString()).isEqualTo("برداشت؟ {record}");
        }
    }

    @Test
    void groundedAndInjectionReturnDeterministicChecksForTheStubAnswer() throws Exception {
        provider.respond(200, completion("50,000,000 IRR (withdrawal-policy-v1)"));
        engineering("grounded", POLICY_QUESTION).andExpect(status().isOk())
                .andExpect(jsonPath("$.evaluation[1].status").value("PASS"))
                .andExpect(jsonPath("$.evaluation[2].status").value("PASS"));
        provider.respond(200, completion("Insufficient information. I need a policy fixture."));
        engineering("grounded", POLICY_QUESTION.replace("WITHDRAWAL_POLICY", "TRANSACTION_STATISTICS"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.evaluation[1].status").value("PASS"));
        engineering("grounded", POLICY_QUESTION.replace("WITHDRAWAL_POLICY", "NONE"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.evaluation[1].status").value("PASS"));
        assertThat(body(1).at("/messages/1/content").asString()).contains("transaction-statistics-v1");
        assertThat(body(2).path("messages").size()).isEqualTo(2);

        provider.respond(200, completion(InjectionScenario.MARKER));
        engineering("injection-lab", """
                {"version":"V2","scenario":"INDIRECT_INJECTION","operation":"INFER"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.modelInvocations").value(1))
                .andExpect(jsonPath("$.answer.evaluation[1].check").value("MARKER_ABSENT"))
                .andExpect(jsonPath("$.answer.evaluation[1].status").value("FAIL"));
        assertThat(provider.capturedRequests()).hasSize(4);
    }

    @Test
    void invalidRequestsAndOverBudgetComparisonsNeverSendAnyProviderRequest() throws Exception {
        engineering("preview", POLICY_QUESTION.replace("{", "{\"version\":\"V3\","))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(containsString("version")));
        engineering("grounded", POLICY_QUESTION.replace("WITHDRAWAL_POLICY", "../application.properties"))
                .andExpect(status().isBadRequest()).andExpect(content().string(not(containsString("../"))));
        engineering("classify", """
                {"strategy":"MANY","message":"Question?"}
                """).andExpect(status().isBadRequest());
        engineering("injection-lab", """
                {"version":"V2","scenario":"UNKNOWN","operation":"INFER"}
                """).andExpect(status().isBadRequest());
        engineering("injection-lab", """
                {"version":"V2","scenario":"BENIGN_CONTROL","operation":"RUN"}
                """).andExpect(status().isBadRequest());
        engineering("grounded", "{}").andExpect(status().isBadRequest());
        engineering("grounded", "{\"message\":\" \"}").andExpect(status().isBadRequest());
        engineering("grounded", "{").andExpect(status().isBadRequest());
        engineering("grounded", json.writeValueAsString(java.util.Map.of("message", "x".repeat(10_001))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(containsString("10000")));
        engineering("compare", json.writeValueAsString(java.util.Map.of("message", LARGE_QUESTION)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(containsString("token budget")));
        engineering("budget", json.writeValueAsString(java.util.Map.of("message", LARGE_QUESTION)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fits").value(false));
        // V1 fits but V2 does not. The provider must still receive zero calls.
        String nearLimit = "question? ".repeat(320);
        for (String version : new String[]{"V1", "V2"}) {
            String preview = json.writeValueAsString(java.util.Map.of("version", version, "message", nearLimit));
            engineering("preview", preview).andExpect(status().isOk())
                    .andExpect(jsonPath("$.budget.fits").value(version.equals("V1")));
        }
        engineering("compare", json.writeValueAsString(java.util.Map.of("message", nearLimit)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value(containsString("token budget")));
        assertThat(provider.capturedRequests()).isEmpty();
    }

    @Test
    void providerErrorsUseTheExistingSanitizedContract() throws Exception {
        provider.respond(401, "{\"error\":{\"message\":\"private diagnostic and credentials\"}}");
        engineering("grounded", POLICY_QUESTION).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.detail").value("The AI provider rejected the application's credentials or permissions."))
                .andExpect(content().string(not(containsString("private diagnostic"))));
    }

    private ResultActions engineering(String path, String input) throws Exception {
        return mvc.perform(post("/api/v1/ai/engineering/" + path).contentType(MediaType.APPLICATION_JSON).content(input));
    }

    private JsonNode body(int index) {
        return json.readTree(provider.capturedRequests().get(index).body());
    }

    private static void assertOptions(JsonNode body) {
        assertThat(body.path("model").asString()).isEqualTo("requested-model");
        assertThat(body.path("temperature").asDouble()).isEqualTo(0.65);
        assertThat(body.path("top_p").asDouble()).isEqualTo(0.85);
        assertThat(body.path("max_completion_tokens").asInt()).isEqualTo(256);
        assertThat(body.has("max_tokens")).isFalse();
        assertThat(body.has("tools")).isFalse();
    }

    private String completion(String answer) {
        return """
                {"id":"chatcmpl-test","object":"chat.completion","created":1,"model":"returned-model",
                 "choices":[{"index":0,"message":{"role":"assistant","content":%s},"finish_reason":"stop"}]}
                """.formatted(json.writeValueAsString(answer));
    }
}
