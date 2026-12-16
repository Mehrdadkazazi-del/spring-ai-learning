package com.fiat.spring_ai_learning;

import java.io.InterruptedIOException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "LLM_BASE_URL=https://example.invalid/gateway/v1/",
        "LLM_API_KEY=test-key-not-a-secret",
        "LLM_MODEL=requested-model",
        "spring.ai.openai.max-retries=0"
})
@ActiveProfiles("openai")
@Import(ChatEndpointsTests.FakeProviderConfig.class)
class ChatEndpointsTests {

    private static final String REQUEST = """
            {"message":"What is Spring AI?"}
            """;
    private static final String COMPLETION = """
            {"id":"test-completion","object":"chat.completion","created":1700000000,"model":"returned-model",
             "choices":[{"index":0,"message":{"role":"assistant","content":"Spring AI connects applications to models."},
                         "finish_reason":"stop"}]%s}
            """;
    private static final String USAGE = """
            ,"usage":{"prompt_tokens":12,"completion_tokens":8,"total_tokens":21}
            """;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ProviderStub provider;

    @Autowired
    private ObjectMapper json;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
        provider.reset();
    }

    @Test
    void autoConfiguredBuilderIsPrototypeAndFiatChatClientIsSingleton() {
        assertThat(context.getBean(ChatClient.Builder.class)).isNotSameAs(context.getBean(ChatClient.Builder.class));
        assertThat(context.getBean("fiatChatClient")).isSameAs(context.getBean("fiatChatClient"));
    }

    @Test
    void basicChatSendsSystemAndUserMessagesToTheConfiguredApiPrefix() throws Exception {
        chat("/chat", REQUEST).andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Spring AI connects applications to models."));

        assertThat(provider.requests).hasSize(1);
        CapturedRequest sent = provider.requests.getFirst();
        assertThat(sent.path()).isEqualTo("/gateway/v1/chat/completions");
        var payload = json.readTree(sent.body());
        assertThat(payload.path("model").asString()).isEqualTo("requested-model");
        assertThat(payload.path("messages").size()).isEqualTo(2);
        assertThat(payload.at("/messages/0/role").asString()).isEqualTo("system");
        assertThat(payload.at("/messages/0/content").asString()).contains("Never fabricate financial data.");
        assertThat(payload.at("/messages/1/role").asString()).isEqualTo("user");
        assertThat(payload.at("/messages/1/content").asString()).isEqualTo("What is Spring AI?");
    }

    @Test
    void metadataUsesTheProviderValuesFromOneResponse() throws Exception {
        chat("/chat/metadata", REQUEST).andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value("Spring AI connects applications to models."))
                .andExpect(jsonPath("$.model").value("returned-model"))
                .andExpect(jsonPath("$.usage.promptTokens").value(12))
                .andExpect(jsonPath("$.usage.completionTokens").value(8))
                .andExpect(jsonPath("$.usage.totalTokens").value(21))
                .andExpect(jsonPath("$.finishReason").value("STOP"))
                .andExpect(jsonPath("$.latencyMs").isNumber());
        assertThat(provider.requests).hasSize(1);
    }

    @Test
    void omittedUsageIsNullInsteadOfZeroCounts() throws Exception {
        provider.replyBody = COMPLETION.formatted("");
        chat("/chat/metadata", REQUEST).andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("returned-model"))
                .andExpect(jsonPath("$.usage").value(nullValue()));
        assertThat(provider.requests).hasSize(1);
    }

    @Test
    void invalidRequestsNeverReachTheProvider() throws Exception {
        for (String endpoint : List.of("/chat", "/chat/metadata")) {
            for (String invalid : List.of("", "{", "{}", "{\"message\":null}", "{\"message\":\"\"}",
                    "{\"message\":\"  \"}", json.writeValueAsString(Map.of("message", "x".repeat(10_001))))) {
                chat(endpoint, invalid).andExpect(status().isBadRequest())
                        .andExpect(content().contentTypeCompatibleWith(org.springframework.http.MediaType.APPLICATION_PROBLEM_JSON));
            }
        }
        assertThat(provider.requests).isEmpty();
    }

    @Test
    void providerHttpErrorsUseSanitizedGatewayResponses() throws Exception {
        provider.replyBody = """
                {"error":{"message":"private provider diagnostic","type":"provider_error","code":null,"param":null}}
                """;
        for (int[] statuses : new int[][]{{401, 502}, {403, 502}, {429, 503}, {500, 502}, {503, 503}, {504, 504}}) {
            provider.replyStatus = statuses[0];
            chat("/chat", REQUEST).andExpect(status().is(statuses[1]))
                    .andExpect(content().string(not(containsString("private provider diagnostic"))));
        }
        assertThat(provider.requests).hasSize(6);
    }

    @Test
    void connectionTimeoutUsesGatewayTimeoutAndHidesTheCause() throws Exception {
        provider.timeout = true;
        chat("/chat/metadata", REQUEST).andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.detail").value("The AI provider timed out."))
                .andExpect(content().string(not(containsString("private timeout diagnostic"))));
        assertThat(provider.requests).hasSize(1);
    }

    @Test
    void unexpectedApplicationFailureDoesNotExposeInternalDetails() throws Exception {
        provider.applicationFailure = true;
        chat("/chat", REQUEST).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.detail").value("An unexpected error occurred."))
                .andExpect(content().string(not(containsString("private application diagnostic"))));
    }

    private ResultActions chat(String path, String body) throws Exception {
        return mvc.perform(post("/api/v1/ai" + path)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeProviderConfig {

        @Bean
        ProviderStub providerStub() {
            return new ProviderStub();
        }

        @Bean
        OpenAiHttpClientBuilderCustomizer fakeProviderTransport(ProviderStub stub) {
            return builder -> builder.interceptor(stub);
        }
    }

    record CapturedRequest(String path, String body) {
    }

    static final class ProviderStub implements Interceptor {

        private final List<CapturedRequest> requests = new ArrayList<>();
        private int replyStatus;
        private String replyBody;
        private boolean timeout;
        private boolean applicationFailure;

        void reset() {
            requests.clear();
            replyStatus = 200;
            replyBody = COMPLETION.formatted(USAGE);
            timeout = false;
            applicationFailure = false;
        }

        List<CapturedRequest> capturedRequests() {
            return List.copyOf(requests);
        }

        void respond(int status, String body) {
            replyStatus = status;
            replyBody = body;
        }

        @Override
        public Response intercept(Chain chain) throws IOException {
            var request = chain.request();
            var body = new Buffer();
            request.body().writeTo(body);
            requests.add(new CapturedRequest(request.url().encodedPath(), body.readUtf8()));
            if (timeout) {
                throw new InterruptedIOException("private timeout diagnostic");
            }
            if (applicationFailure) {
                throw new IllegalStateException("private application diagnostic");
            }
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(replyStatus).message("Stub provider response")
                    .body(ResponseBody.create(replyBody, MediaType.get("application/json")))
                    .build();
        }
    }
}
