package com.fiat.spring_ai_learning.embedding;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "EMBEDDING_BASE_URL=https://embeddings.example.invalid/gateway/v1",
        "EMBEDDING_API_KEY=embedding-test-key",
        "EMBEDDING_MODEL=embedding-test-model",
        "EMBEDDING_DIMENSIONS=3"
})
@ActiveProfiles("embedding")
@Import(EmbeddingEndpointsTests.FakeEmbeddings.class)
class EmbeddingEndpointsTests {

    @Autowired private WebApplicationContext context;
    @Autowired private VectorStore store;
    @Autowired private EmbeddingModel model;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void returnsProviderVectorAndRunsWithChatDisabled() throws Exception {
        assertThat(context.getBeansOfType(ChatModel.class)).isEmpty();
        assertThat(store).isInstanceOf(SimpleVectorStore.class);
        request("/embed", """
                {"text":"withdrawal"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("reported-embedding-model"))
                .andExpect(jsonPath("$.dimensions").value(3))
                .andExpect(jsonPath("$.vector[0]").value(1.0))
                .andExpect(jsonPath("$.vector[2]").value(0.0));
    }

    @Test
    void computesCosineSimilarity() throws Exception {
        request("/compare", """
                {"text1":"withdrawal", "text2":"deposit"}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.cosineSimilarity").value(0.0));
        request("/compare", """
                {"text1":"withdrawal", "text2":"send my balance to a bank"}
                """).andExpect(status().isOk()).andExpect(jsonPath("$.cosineSimilarity").value(1.0));
        request("/compare", """
                {"text1":"withdrawal", "text2":"settlement"}
                """).andExpect(status().isOk())
                .andExpect(jsonPath("$.cosineSimilarity").value(org.hamcrest.Matchers.closeTo(0.8, 0.000001)));
    }

    @Test
    void usesProviderIndicesToAlignTheBatch() {
        var vectors = model.embed(List.of("withdrawal", "deposit"));
        assertThat(vectors.get(0)).containsExactly(1.0f, 0.0f, 0.0f);
        assertThat(vectors.get(1)).containsExactly(0.0f, 1.0f, 0.0f);
    }

    @Test
    void rejectsDimensionMismatchZeroVectorsAndProviderFailure() throws Exception {
        request("/embed", """
                {"text":"bad dimensions"}
                """).andExpect(status().isBadGateway());
        request("/compare", """
                {"text1":"zero", "text2":"withdrawal"}
                """).andExpect(status().isBadGateway());
        request("/search", """
                {"query":"bad dimensions", "topK":3, "similarityThreshold":0.5}
                """).andExpect(status().isBadGateway());
        request("/embed", """
                {"text":"provider unavailable"}
                """).andExpect(status().isServiceUnavailable());
    }

    @Test
    void indexesMetadataAppliesTopKAndThresholdAndReplacesIds() throws Exception {
        try {
            request("/documents", """
                    {"documents":[
                      {"id":"w","text":"withdrawal","metadata":{"category":"withdrawal","source":"fictional"}},
                      {"id":"s","text":"settlement","metadata":{"category":"settlement","source":"fictional"}},
                      {"id":"d","text":"deposit","metadata":{"category":"deposit","source":"fictional"}}
                    ]}
                    """).andExpect(status().isOk()).andExpect(jsonPath("$.ids.length()").value(3));
            search(3, 0.5).andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].id").value("w"))
                    .andExpect(jsonPath("$[0].text").value("withdrawal"))
                    .andExpect(jsonPath("$[0].metadata.source").value("fictional"))
                    .andExpect(jsonPath("$[0].metadata.category").value("withdrawal"))
                    .andExpect(jsonPath("$[0].score").value(1.0))
                    .andExpect(jsonPath("$[1].id").value("s"));
            search(1, 0.5).andExpect(jsonPath("$.length()").value(1));
            search(3, 0.9).andExpect(jsonPath("$.length()").value(1));

            request("/documents", """
                    {"documents":[{"id":"w","text":"deposit","metadata":{"category":"deposit","source":"fictional"}}]}
                    """).andExpect(status().isOk());
            search(3, 0.5).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value("s"));
        } finally {
            store.delete(List.of("w", "s", "d"));
        }
    }

    @Test
    void validatesRequestBounds() throws Exception {
        request("/embed", """
                {"text":" "}
                """).andExpect(status().isBadRequest());
        request("/compare", """
                {"text1":"withdrawal"}
                """).andExpect(status().isBadRequest());
        request("/documents", """
                {"documents":[{"id":"bad id","text":"withdrawal","metadata":{"category":"withdrawal","source":"fictional"}}]}
                """).andExpect(status().isBadRequest());
        request("/documents", """
                {"documents":[
                  {"id":"same","text":"withdrawal","metadata":{"category":"withdrawal","source":"fictional"}},
                  {"id":"same","text":"deposit","metadata":{"category":"deposit","source":"fictional"}}
                ]}
                """).andExpect(status().isBadRequest());
        request("/search", """
                {"query":"withdrawal", "topK":11, "similarityThreshold":0.5}
                """).andExpect(status().isBadRequest());
        request("/search", """
                {"query":"withdrawal", "topK":1, "similarityThreshold":1.1}
                """).andExpect(status().isBadRequest());
    }

    @Test
    void ragGenerationRequiresChatOnlyWhenRetrievalFindsEvidence() throws Exception {
        String id = "rag-chat-disabled";
        store.add(List.of(org.springframework.ai.document.Document.builder().id(id).text("withdrawal").build()));
        try {
            String question = """
                    {"question":"withdrawal","topK":1,"similarityThreshold":0.9}
                    """;
            mvc.perform(post("/api/v1/ai/rag/preview").contentType("application/json").content(question))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.retrievedDocuments[0].id").value(id));
            mvc.perform(post("/api/v1/ai/rag/ask").contentType("application/json").content(question))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.detail").value("RAG generation requires the chat integration."));
            mvc.perform(post("/api/v1/ai/rag/ask").contentType("application/json").content("""
                    {"question":"deposit","topK":1,"similarityThreshold":0.9}
                    """)).andExpect(status().isOk()).andExpect(jsonPath("$.retrievedSources").isEmpty());
        } finally {
            store.delete(List.of(id));
        }
    }

    @Test
    void advisorEndpointsRequireChatBeforeSearching() throws Exception {
        for (String endpoint : List.of("/ask", "/default", "/filter")) {
            mvc.perform(post("/api/v1/ai/rag/advisor" + endpoint).contentType("application/json").content("""
                    {"question":"This query must not reach the fake embedding provider.","category":"operations"}
                    """)).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.detail").value("Advisor RAG requires the chat integration."));
        }
    }

    private ResultActions search(int topK, double threshold) throws Exception {
        return request("/search", """
                {"query":"send my balance to a bank", "topK":%d, "similarityThreshold":%s}
                """.formatted(topK, threshold)).andExpect(status().isOk());
    }

    @Test
    void etlRetriesRefreshOneSearchableChunkInTheLesson8Store() throws Exception {
        var file = new MockMultipartFile("file", "rules.txt", "text/plain", "withdrawal".getBytes(StandardCharsets.UTF_8));
        var preview = mvc.perform(multipart("/api/v1/ai/etl/preview").file(file)
                        .param("sourceId", "fictional-rules").param("category", "operations"))
                .andExpect(status().isOk()).andReturn();
        String id = context.getBean(ObjectMapper.class).readTree(preview.getResponse().getContentAsByteArray())
                .at("/chunks/0/id").asString();
        try {
            for (String category : List.of("operations", "finance")) {
                mvc.perform(multipart("/api/v1/ai/etl/ingest").file(file)
                                .param("sourceId", "fictional-rules").param("category", category))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.ingestedChunks").value(1));
            }
            search(10, 0.9).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].id").value(id))
                    .andExpect(jsonPath("$[0].metadata.sourceId").value("fictional-rules"))
                    .andExpect(jsonPath("$[0].metadata.category").value("finance"));
        }
        finally {
            store.delete(List.of(id));
        }
    }

    private ResultActions request(String endpoint, String body) throws Exception {
        return mvc.perform(post("/api/v1/ai/embedding" + endpoint)
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON).content(body));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeEmbeddings {
        @Bean
        OpenAiHttpClientBuilderCustomizer fakeEmbeddingTransport(ObjectMapper json) {
            return builder -> builder.interceptor(chain -> {
                var request = chain.request();
                var buffer = new Buffer();
                request.body().writeTo(buffer);
                var body = json.readTree(buffer.readUtf8());
                assertThat(request.url().encodedPath()).isEqualTo("/gateway/v1/embeddings");
                assertThat(request.header("Authorization")).isEqualTo("Bearer embedding-test-key");
                assertThat(body.path("model").asString()).isEqualTo("embedding-test-model");
                assertThat(body.path("dimensions").asInt()).isEqualTo(3);
                assertThat(body.path("encoding_format").asString()).isEqualTo("float");

                var inputs = body.path("input");
                if ("provider unavailable".equals(inputs.get(0).asString())) {
                    return reply(request, 503, "{}");
                }
                var data = new ArrayList<Map<String, Object>>();
                for (int index = inputs.size() - 1; index >= 0; index--) {
                    data.add(Map.of("object", "embedding", "index", index,
                            "embedding", vector(inputs.get(index).asString())));
                }
                return reply(request, 200, json.writeValueAsString(Map.of(
                        "object", "list", "model", "reported-embedding-model", "data", data,
                        "usage", Map.of("prompt_tokens", 1, "total_tokens", 1))));
            });
        }

        private static Response reply(okhttp3.Request request, int code, String body) {
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(code).message("Stub embedding provider")
                    .body(ResponseBody.create(body, MediaType.get("application/json"))).build();
        }

        private static float[] vector(String text) {
            return switch (text) {
                case "withdrawal", "send my balance to a bank" -> new float[]{1, 0, 0};
                case "settlement" -> new float[]{0.8f, 0.6f, 0};
                case "deposit" -> new float[]{0, 1, 0};
                case "bad dimensions" -> new float[]{1, 0};
                case "zero" -> new float[]{0, 0, 0};
                default -> throw new AssertionError("Unexpected embedding input: " + text);
            };
        }
    }
}
