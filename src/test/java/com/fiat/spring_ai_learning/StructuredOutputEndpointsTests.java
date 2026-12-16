package com.fiat.spring_ai_learning;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import tools.jackson.databind.node.ObjectNode;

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
class StructuredOutputEndpointsTests {

    private static final String ROOT = "/api/v1/ai/structured/";
    private static final String CONCEPT = """
            {"concept":"Prompt","summary":"An ordered model request","difficulty":"BEGINNER","keyPoints":["Roles"]}
            """.strip();
    private static final String INTENT = """
            {"intent":"TRANSACTION_STATISTICS","operation":"WITHDRAWAL","status":"FAILED","timeRange":"YESTERDAY",
            "requestedMetrics":["COUNT"],"clarificationRequired":false,"clarificationQuestion":null}
            """;
    private static final String ANSWER = """
            {"status":"ANSWERED","answer":"The fictional minimum is 100,000 IRR.",
            "sourceIds":["withdrawal-policy-v1"],"missingInformation":[]}
            """;
    private static final String INSUFFICIENT = """
            {"status":"INSUFFICIENT_INFORMATION","answer":"","sourceIds":[],"missingInformation":["A fixture is needed."]}
            """;
    private static final String QUESTION = "What is a {Prompt}?";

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
    void offlineEndpointsNeverInvokeTheProvider() throws Exception {
        send("schema", Map.of("outputType", "CONCEPT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.schema.type").value("object"))
                .andExpect(jsonPath("$.javaType").value(containsString("ConceptExplanation")));
        send("schema", Map.of("outputType", "java.lang.String"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("UNSUPPORTED_OUTPUT_TYPE"));
        send("schema", Map.of("outputType", "MAP"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SCHEMA_UNAVAILABLE"));
        send("format", Map.of("outputType", "MAP")).andExpect(status().isOk())
                .andExpect(jsonPath("$.format").value(containsString("java.util.HashMap")))
                .andExpect(jsonPath("$.hasSchema").value(false));
        send("format", Map.of("outputType", "LIST")).andExpect(status().isOk())
                .andExpect(jsonPath("$.format").value(containsString("comma-separated")));
        send("format", Map.of("outputType", "CONCEPT")).andExpect(status().isOk())
                .andExpect(jsonPath("$.format").value(containsString("JSON Schema")));
        send("convert", Map.of("outputType", "CONCEPT", "raw", "```json\n" + CONCEPT + "\n```"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.value.concept").value("Prompt"));
        send("convert", Map.of("outputType", "CONCEPT", "raw", "{\"concept\":"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.conversion.status").value("FAIL"))
                .andExpect(jsonPath("$.conversion.violations[0].code").value("MALFORMED_JSON"));
        send("validate", Map.of("outputType", "CONCEPT", "raw", "{}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.conversion.status").value("PASS"))
                .andExpect(jsonPath("$.structural.status").value("FAIL"))
                .andExpect(jsonPath("$.beanValidation.status").value("FAIL"))
                .andExpect(jsonPath("$.valid").value(false));
        send("validate", Map.of("outputType", "CONCEPT", "raw", "a".repeat(16_001)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_RAW_INPUT"));
        assertThat(provider.capturedRequests()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"bean, $.value.concept", "entity, $.value.concept", "generic, $.value[0].concept",
            "map, $.value.concept", "list, $.value[0]"})
    void promptBasedPathsInvokeOnceAndPreserveOptions(String path, String valuePath) throws Exception {
        reply(switch (path) {
            case "generic" -> "[" + CONCEPT + "]";
            case "map" -> "{\"concept\":\"Prompt\"}";
            case "list" -> "Prompt, ChatModel";
            default -> CONCEPT;
        }, "stop");
        send(path, Map.of("message", QUESTION)).andExpect(status().isOk())
                .andExpect(jsonPath(valuePath).value("Prompt"))
                .andExpect(jsonPath("$.mode").value("PROMPT"))
                .andExpect(jsonPath("$.metadata.model").value("returned-model"))
                .andExpect(jsonPath("$.metadata.usage.totalTokens").value(20))
                .andExpect(jsonPath("$.metadata.answer").doesNotExist());
        JsonNode request = singleRequest();
        assertDefaults(request);
        assertThat(request.has("response_format")).isFalse();
        String user = request.path("messages").get(1).path("content").asString();
        assertThat(user).startsWith(QUESTION + System.lineSeparator()).contains(switch (path) {
            case "map" -> "java.util.HashMap";
            case "list" -> "comma-separated";
            default -> "JSON Schema";
        });
    }

    @Test
    void nativeJsonObjectAndStrictSchemaHaveDifferentWireOptions() throws Exception {
        reply(CONCEPT, "stop");
        send("native", Map.of("message", QUESTION, "mode", "JSON_OBJECT")).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("JSON_OBJECT"));
        JsonNode object = singleRequest();
        assertDefaults(object);
        assertThat(object.path("response_format")).isEqualTo(json.readTree("{\"type\":\"json_object\"}"));
        assertThat(object.path("messages").get(0).path("content").asString()).contains("JSON object");
        assertThat(object.path("messages").get(1).path("content").asString()).isEqualTo(QUESTION);
        provider.reset();

        reply(CONCEPT, "stop");
        send("native", Map.of("message", QUESTION)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("JSON_SCHEMA"));
        JsonNode schema = singleRequest();
        assertDefaults(schema);
        assertNativeSchema(schema);
        assertThat(schema.path("messages").get(1).path("content").asString()).isEqualTo(QUESTION);
        assertThat(schema.path("messages").toString()).doesNotContain("JSON Schema");
    }

    @Test
    void comparisonOnlyVariesDeliveryOfFormatAndInvokesTwice() throws Exception {
        reply(CONCEPT, "stop");
        send("compare", Map.of("message", QUESTION)).andExpect(status().isOk())
                .andExpect(jsonPath("$.modelInvocations").value(2))
                .andExpect(jsonPath("$.prompt.mode").value("PROMPT"))
                .andExpect(jsonPath("$.nativeResult.mode").value("JSON_SCHEMA"));
        var requests = provider.capturedRequests();
        assertThat(requests).hasSize(2);
        var prompt = (ObjectNode) json.readTree(requests.getFirst().body());
        var nativeRequest = (ObjectNode) json.readTree(requests.getLast().body());
        assertDefaults(prompt);
        assertNativeSchema(nativeRequest);
        assertThat(prompt.path("messages").get(1).path("content").asString()).startsWith(QUESTION).contains("JSON Schema");
        assertThat(nativeRequest.path("messages").get(1).path("content").asString()).isEqualTo(QUESTION);
        assertThat(prompt.path("messages").get(0)).isEqualTo(nativeRequest.path("messages").get(0));
        prompt.remove("messages");
        nativeRequest.remove("messages");
        nativeRequest.remove("response_format");
        assertThat(prompt).isEqualTo(nativeRequest);
    }

    @ParameterizedTest
    @CsvSource({"How many withdrawals failed yesterday?", "تعداد برداشت‌های ناموفق دیروز چقدر بوده؟"})
    void intentUsesBilingualPromptAndValidatesTypedResults(String question) throws Exception {
        reply(INTENT, "stop");
        send("intent", Map.of("message", question)).andExpect(status().isOk())
                .andExpect(jsonPath("$.value.operation").value("WITHDRAWAL"))
                .andExpect(jsonPath("$.value.timeRange").value("YESTERDAY"))
                .andExpect(jsonPath("$.value.requestedMetrics[0]").value("COUNT"));
        var messages = singleRequest().path("messages");
        assertThat(messages.get(0).path("content").asString()).contains("و بعدش چی شد؟", "Never compute dates");
        assertThat(messages.get(1).path("content").asString()).startsWith(question);
    }

    @Test
    void groundingUsesOnlyTheAuthorizedFixtureAndFailsClosedWithoutIt() throws Exception {
        String question = "What is the minimum withdrawal amount?";
        reply(ANSWER, "stop");
        send("grounded", Map.of("message", question, "contextId", "WITHDRAWAL_POLICY")).andExpect(status().isOk())
                .andExpect(jsonPath("$.value.sourceIds[0]").value("withdrawal-policy-v1"));
        var messages = singleRequest().path("messages");
        assertThat(messages).hasSize(3);
        assertThat(messages.get(1).path("content").asString()).contains("withdrawal-policy-v1", "100,000 IRR");

        provider.reset();
        reply(ANSWER, "stop");
        send("grounded", Map.of("message", question)).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("OUTPUT_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.validation.semantic.status").value("FAIL"))
                .andExpect(content().string(not(containsString("100,000 IRR"))));
        assertThat(singleRequest().path("messages")).hasSize(2);

        provider.reset();
        reply(INSUFFICIENT, "stop");
        send("grounded", Map.of("message", question)).andExpect(status().isOk())
                .andExpect(jsonPath("$.value.status").value("INSUFFICIENT_INFORMATION"));
        singleRequest();
    }

    @Test
    void invalidOutputsHaveSafeErrorsAndNeverTriggerSemanticRetries() throws Exception {
        reply("", "stop");
        send("bean", Map.of("message", QUESTION)).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("EMPTY_OUTPUT"));
        singleRequest();
        provider.reset();

        reply("{PRIVATE_SYNTHETIC_ANSWER", "stop");
        send("entity", Map.of("message", QUESTION)).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("MALFORMED_JSON"))
                .andExpect(content().string(not(containsString("PRIVATE_SYNTHETIC_ANSWER"))));
        singleRequest();
        provider.reset();

        reply(CONCEPT.replace("BEGINNER", "PRIVATE_ENUM"), "stop");
        send("bean", Map.of("message", QUESTION)).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("CONVERSION_FAILED"))
                .andExpect(content().string(not(containsString("PRIVATE_ENUM"))));
        singleRequest();
        provider.reset();

        reply(CONCEPT.replace("An ordered model request", ""), "stop");
        send("bean", Map.of("message", QUESTION)).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.validation.beanValidation.violations[0].code").value("NOT_BLANK"));
        singleRequest();
        provider.reset();

        reply(CONCEPT, "length");
        send("bean", Map.of("message", QUESTION)).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("OUTPUT_INCOMPLETE"));
        singleRequest();
    }

    @Test
    void invalidClientInputsMakeZeroCallsAndNativeRejectionDoesNotFallBack() throws Exception {
        send("native", Map.of("message", QUESTION, "mode", "PROMPT")).andExpect(status().isBadRequest());
        send("compare", Map.of("message", " ")).andExpect(status().isBadRequest());
        send("compare", Map.of("message", "a".repeat(4_001))).andExpect(status().isBadRequest());
        send("grounded", Map.of("message", QUESTION, "contextId", "user-supplied-path")).andExpect(status().isBadRequest());
        assertThat(provider.capturedRequests()).isEmpty();

        provider.respond(400, "{\"error\":{\"message\":\"PRIVATE_PROVIDER_BODY\"}}");
        send("native", Map.of("message", QUESTION)).andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("NATIVE_REQUEST_REJECTED"))
                .andExpect(content().string(not(containsString("PRIVATE_PROVIDER_BODY"))));
        assertNativeSchema(singleRequest());
    }

    private ResultActions send(String path, Map<String, ?> body) throws Exception {
        return mvc.perform(post(ROOT + path).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private void reply(String text, String finish) {
        var response = json.createObjectNode().put("id", "test-completion").put("object", "chat.completion")
                .put("created", 1700000000).put("model", "returned-model");
        var choice = response.putArray("choices").addObject().put("index", 0).put("finish_reason", finish);
        choice.putObject("message").put("role", "assistant").put("content", text);
        response.putObject("usage").put("prompt_tokens", 12).put("completion_tokens", 8).put("total_tokens", 20);
        provider.respond(200, response.toString());
    }

    private JsonNode singleRequest() {
        var requests = provider.capturedRequests();
        assertThat(requests).hasSize(1);
        assertThat(requests.getFirst().path()).isEqualTo("/gateway/v1/chat/completions");
        return json.readTree(requests.getFirst().body());
    }

    private static void assertDefaults(JsonNode request) {
        assertThat(request.path("model").asString()).isEqualTo("requested-model");
        assertThat(request.path("temperature").asDouble()).isEqualTo(0.65);
        assertThat(request.path("top_p").asDouble()).isEqualTo(0.85);
        assertThat(request.path("max_completion_tokens").asInt()).isEqualTo(175);
    }

    private static void assertNativeSchema(JsonNode request) {
        var format = request.path("response_format");
        assertThat(format.path("type").asString()).isEqualTo("json_schema");
        var specification = format.path("json_schema");
        assertThat(specification.path("name").asString()).isEqualTo("json_schema");
        assertThat(specification.path("strict").asBoolean()).isTrue();
        var schema = specification.path("schema");
        assertThat(schema.path("type").asString()).isEqualTo("object");
        assertThat(schema.path("additionalProperties").asBoolean()).isFalse();
        assertThat(schema.path("required").toString()).contains("concept", "summary", "difficulty", "keyPoints");
    }
}
