package com.fiat.spring_ai_learning.rag.advisor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.metadata.ChatResponseMetadata;
import org.springframework.ai.chat.metadata.DefaultUsage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "LLM_BASE_URL=https://chat.example.invalid/v1", "LLM_API_KEY=test-key", "LLM_MODEL=test-model",
        "EMBEDDING_BASE_URL=https://embedding.example.invalid/v1", "EMBEDDING_API_KEY=test-key",
        "EMBEDDING_MODEL=test-embedding", "EMBEDDING_DIMENSIONS=3"
})
@ActiveProfiles({"openai", "embedding"})
@Import(RagAdvisorEndpointsTests.FakeIntegrations.class)
class RagAdvisorEndpointsTests {

    private static final String QUESTION = "Who approves large withdrawals?";
    private static final String UNRELATED_QUESTION = "How hot is the Sun?";
    private static final String ANSWER = "A recorded answer from the test chat model.";
    private static final Document WITHDRAWAL = Document.builder().id("withdrawal-chunk")
            .text("Withdrawals above 5,000 training credits need two Finance approvals.")
            .metadata(Map.of("fileName", "fiat-withdrawal-rules.txt", "category", "operations",
                    "sourceId", "fiat-withdrawal-rules", "chunkIndex", 0))
            .build();
    private static final Document SETTLEMENT = Document.builder().id("settlement-chunk")
            .text("Only the settlement lead can release the hold after reconciliation.")
            .metadata(Map.of("fileName", "fiat-settlement-rules.pdf", "category", "operations",
                    "sourceId", "fiat-settlement-rules", "chunkIndex", 1, "page_number", 2))
            .build();
    private static final Document OTHER = Document.builder().id("other-chunk")
            .text("Finance publishes a fictional training bulletin.")
            .metadata(Map.of("category", "training", "sourceId", "fiat-training"))
            .build();

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper json;
    @Autowired private RecordingVectorStore store;
    @Autowired private RecordingChatModel model;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        store.searches.clear();
        store.unavailable = false;
        model.prompts.clear();
        model.answer = ANSWER;
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void requestAdvisorRetrievesOnceAndReturnsTheAdvisorDocumentsAndProviderMetadata() throws Exception {
        String question = "چه کسی برداشت‌های بزرگ را تأیید می‌کند؟ {literal}";
        advisor("/ask", Map.of("question", question, "topK", 2, "similarityThreshold", 0.85))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.question").value(question))
                .andExpect(jsonPath("$.answer").value(ANSWER))
                .andExpect(jsonPath("$.retrievedDocumentCount").value(2))
                .andExpect(jsonPath("$.retrievedDocuments[0].id").value(WITHDRAWAL.getId()))
                .andExpect(jsonPath("$.retrievedDocuments[0].text").value(WITHDRAWAL.getText()))
                .andExpect(jsonPath("$.retrievedDocuments[0].metadata.fileName").value("fiat-withdrawal-rules.txt"))
                .andExpect(jsonPath("$.retrievedDocuments[0].metadata.chunkIndex").value(0))
                .andExpect(jsonPath("$.retrievedDocuments[0].score").value(1.0))
                .andExpect(jsonPath("$.retrievedDocuments[0].reference").doesNotExist())
                .andExpect(jsonPath("$.retrievedDocuments[1].id").value(OTHER.getId()))
                .andExpect(jsonPath("$.model").value("offline-chat"))
                .andExpect(jsonPath("$.usage.promptTokens").value(30))
                .andExpect(jsonPath("$.usage.completionTokens").value(5))
                .andExpect(jsonPath("$.usage.totalTokens").value(35))
                .andExpect(jsonPath("$.totalLatencyMs").isNumber());
        assertThat(store.searches).containsExactly(SearchRequest.builder().query(question)
                .topK(2).similarityThreshold(0.85).build());
        assertThat(model.prompts).hasSize(1);
        Prompt prompt = model.prompts.getFirst();
        assertThat(prompt.getUserMessage().getText()).startsWith(question)
                .contains(WITHDRAWAL.getText(), OTHER.getText())
                .doesNotContain(SETTLEMENT.getText());
        assertThat(prompt.getSystemMessage().getText()).isEqualTo(RagAdvisorConfig.SYSTEM_PROMPT)
                .doesNotContain(WITHDRAWAL.getText());
    }

    @Test
    void defaultAdvisorRunsWithFixedSettingsAndStaysOffOtherEndpoints() throws Exception {
        advisor("/ask", Map.of("question", QUESTION, "topK", 1, "similarityThreshold", 0.95))
                .andExpect(status().isOk()).andExpect(jsonPath("$.retrievedDocumentCount").value(1));
        advisor("/default", Map.of("question", QUESTION))
                .andExpect(status().isOk()).andExpect(jsonPath("$.retrievedDocumentCount").value(3));
        assertThat(store.searches).containsExactly(
                SearchRequest.builder().query(QUESTION).topK(1).similarityThreshold(0.95).build(),
                SearchRequest.builder().query(QUESTION).topK(3).similarityThreshold(0.5).build());
        assertThat(model.prompts.get(1).getUserMessage().getText()).contains(SETTLEMENT.getText());
        assertThat(model.prompts.get(1).getSystemMessage().getText()).isEqualTo(RagAdvisorConfig.SYSTEM_PROMPT);

        request("/chat", Map.of("message", QUESTION)).andExpect(status().isOk());
        assertThat(store.searches).hasSize(2);
        assertThat(model.prompts.get(2).getUserMessage().getText()).isEqualTo(QUESTION);
        assertThat(model.prompts.get(2).getSystemMessage().getText()).isNotEqualTo(RagAdvisorConfig.SYSTEM_PROMPT);

        request("/rag/ask", Map.of("question", QUESTION, "topK", 1, "similarityThreshold", 0.95))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retrievedSources[0].reference").value("[S1]"))
                .andExpect(jsonPath("$.retrievedSources[0].id").value(WITHDRAWAL.getId()));
        assertThat(store.searches).hasSize(3);
        assertThat(model.prompts).hasSize(4);
        var manualPrompt = json.readTree(model.prompts.getLast().getUserMessage().getText());
        assertThat(manualPrompt.get("question").asString()).isEqualTo(QUESTION);
        assertThat(manualPrompt.at("/context/0/reference").asString()).isEqualTo("[S1]");
    }

    @Test
    void runtimeFiltersUseExactEtlMetadataAndDoNotLeakIntoNextRequest() throws Exception {
        advisor("/filter", Map.of("question", QUESTION, "category", "operations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retrievedDocumentCount").value(2))
                .andExpect(jsonPath("$.retrievedDocuments[1].id").value(SETTLEMENT.getId()));
        advisor("/filter", Map.of("question", QUESTION, "sourceId", "fiat-settlement-rules",
                "topK", 1, "similarityThreshold", 0.55))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retrievedDocumentCount").value(1))
                .andExpect(jsonPath("$.retrievedDocuments[0].metadata.page_number").value(2));
        advisor("/filter", Map.of("question", QUESTION, "category", "operations", "sourceId", "fiat-training"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.retrievedDocumentCount").value(0));
        advisor("/ask", Map.of("question", QUESTION))
                .andExpect(status().isOk()).andExpect(jsonPath("$.retrievedDocumentCount").value(3));

        var filters = new FilterExpressionBuilder();
        assertThat(store.searches).hasSize(4);
        assertThat(store.searches).extracting(SearchRequest::getFilterExpression).containsExactly(
                filters.eq("category", "operations").build(),
                filters.eq("sourceId", "fiat-settlement-rules").build(),
                filters.and(filters.eq("category", "operations"), filters.eq("sourceId", "fiat-training")).build(),
                null);
        assertThat(store.searches.get(1).getTopK()).isEqualTo(1);
        assertThat(store.searches.get(1).getSimilarityThreshold()).isEqualTo(0.55);
        assertThat(model.prompts.get(1).getUserMessage().getText())
                .contains(SETTLEMENT.getText()).doesNotContain(WITHDRAWAL.getText(), OTHER.getText());
    }

    @Test
    void emptyAdvisorRetrievalStillCallsChatAndReturnsItsAnswer() throws Exception {
        model.answer = "The provided evidence is insufficient.";
        advisor("/ask", Map.of("question", UNRELATED_QUESTION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value(model.answer))
                .andExpect(jsonPath("$.retrievedDocuments").isEmpty())
                .andExpect(jsonPath("$.retrievedDocumentCount").value(0))
                .andExpect(jsonPath("$.model").value("offline-chat"));
        assertThat(store.searches).hasSize(1);
        assertThat(model.prompts).hasSize(1);
        assertThat(model.prompts.getFirst().getUserMessage().getText())
                .startsWith(UNRELATED_QUESTION).contains("Context information")
                .doesNotContain(WITHDRAWAL.getText(), SETTLEMENT.getText(), OTHER.getText());

        request("/rag/ask", Map.of("question", UNRELATED_QUESTION))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.retrievedDocumentCount").value(0))
                .andExpect(jsonPath("$.generationLatencyMs").value(0));
        assertThat(store.searches).hasSize(2);
        assertThat(model.prompts).hasSize(1);
    }

    @Test
    void validatesSettingsAndRejectsFilterSyntaxBeforeRetrieval() throws Exception {
        for (var body : List.of(Map.of("question", " "), Map.of("question", "x".repeat(2001)),
                Map.of("question", QUESTION, "topK", 0), Map.of("question", QUESTION, "topK", 11),
                Map.of("question", QUESTION, "topK", 1.5),
                Map.of("question", QUESTION, "similarityThreshold", -0.1),
                Map.of("question", QUESTION, "similarityThreshold", 1.1))) {
            advisor("/ask", body).andExpect(status().isBadRequest());
        }
        advisor("/default", Map.of()).andExpect(status().isBadRequest());
        advisor("/filter", Map.of("question", QUESTION)).andExpect(status().isBadRequest());
        advisor("/filter", Map.of("question", QUESTION, "category", "operations' || category == 'training"))
                .andExpect(status().isBadRequest());
        advisor("/filter", Map.of("question", QUESTION, "sourceId", " ")).andExpect(status().isBadRequest());
        assertThat(store.searches).isEmpty();
        assertThat(model.prompts).isEmpty();
    }

    @Test
    void storeFailureReturnsServiceUnavailableBeforeChat() throws Exception {
        store.unavailable = true;
        advisor("/default", Map.of("question", QUESTION)).andExpect(status().isServiceUnavailable());
        assertThat(store.searches).hasSize(1);
        assertThat(model.prompts).isEmpty();
    }

    private ResultActions advisor(String endpoint, Map<String, ?> body) throws Exception {
        return request("/rag/advisor" + endpoint, body);
    }

    private ResultActions request(String endpoint, Map<String, ?> body) throws Exception {
        return mvc.perform(post("/api/v1/ai" + endpoint)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeIntegrations {

        @Bean
        @Primary
        RecordingVectorStore recordingVectorStore() {
            var store = new RecordingVectorStore();
            store.add(List.of(WITHDRAWAL, SETTLEMENT, OTHER));
            return store;
        }

        @Bean
        @Primary
        RecordingChatModel recordingChatModel() {
            return new RecordingChatModel();
        }
    }

    static class RecordingVectorStore extends SimpleVectorStore {
        private final List<SearchRequest> searches = new ArrayList<>();
        private boolean unavailable;

        RecordingVectorStore() {
            super(SimpleVectorStore.builder(new FixtureEmbeddings()));
        }

        @Override
        public List<Document> doSimilaritySearch(SearchRequest request) {
            searches.add(request);
            if (unavailable) {
                throw new DataAccessResourceFailureException("test outage");
            }
            return super.doSimilaritySearch(request);
        }
    }

    static class FixtureEmbeddings implements EmbeddingModel {

        @Override
        public float[] embed(Document document) {
            return vector(document.getText());
        }

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            var input = request.getInstructions();
            return new EmbeddingResponse(IntStream.range(0, input.size())
                    .mapToObj(index -> new Embedding(vector(input.get(index)), index)).toList());
        }

        private static float[] vector(String text) {
            if (text.equals(SETTLEMENT.getText())) {
                return new float[]{0.6f, 0.8f, 0};
            }
            if (text.equals(OTHER.getText())) {
                return new float[]{0.9f, 0.43589f, 0};
            }
            if (text.equals(UNRELATED_QUESTION)) {
                return new float[]{0, 0, 1};
            }
            return new float[]{1, 0, 0};
        }
    }

    static class RecordingChatModel implements ChatModel {
        private final List<Prompt> prompts = new ArrayList<>();
        private String answer;

        @Override
        public ChatResponse call(Prompt prompt) {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))),
                    ChatResponseMetadata.builder().model("offline-chat").usage(new DefaultUsage(30, 5, 35)).build());
        }
    }
}
