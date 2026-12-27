package com.fiat.spring_ai_learning;

import java.nio.charset.StandardCharsets;

import com.fiat.spring_ai_learning.service.AiService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("dev")
class SpringAiLearningApplicationTests {

    @Autowired
    private WebApplicationContext context;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void contextLoads() {
        assertThat(context.getBeansOfType(ChatModel.class)).isEmpty();
        assertThat(context.getBeansOfType(EmbeddingModel.class)).isEmpty();
        assertThat(context.getBeansOfType(VectorStore.class)).isEmpty();
        assertThat(context.getBeansOfType(ChatClient.Builder.class)).isEmpty();
        assertThat(context.containsBean("fiatChatClient")).isFalse();
        assertThat(context.getBeansOfType(AiService.class)).isEmpty();
    }

    @Test
    void chatEndpointsReturnServiceUnavailableWhenDisabled() throws Exception {
        for (String endpoint : new String[]{"/api/v1/ai/chat", "/api/v1/ai/chat/metadata"}) {
            mvc.perform(post(endpoint).contentType(MediaType.APPLICATION_JSON).content("""
                    {"message":"What is Spring AI?"}
                    """))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.detail").value("AI chat is disabled."));
        }
    }

    @Test
    void embeddingEndpointIsAbsentWithoutItsProfile() throws Exception {
        mvc.perform(post("/api/v1/ai/embedding/embed").contentType(MediaType.APPLICATION_JSON).content("""
                {"text":"Withdrawal"}
                """)).andExpect(status().isNotFound());
    }

    @Test
    void ragEndpointsReportMissingEmbeddingIntegration() throws Exception {
        for (String endpoint : new String[]{"/retrieve", "/preview", "/ask"}) {
            mvc.perform(post("/api/v1/ai/rag" + endpoint).contentType(MediaType.APPLICATION_JSON).content("""
                    {"question":"Who approves large withdrawals?"}
                    """)).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.detail").value("RAG retrieval requires the embedding integration."));
        }
    }

    @Test
    void advisorEndpointsReportMissingEmbeddingIntegration() throws Exception {
        for (String endpoint : new String[]{"/ask", "/default", "/filter"}) {
            mvc.perform(post("/api/v1/ai/rag/advisor" + endpoint).contentType(MediaType.APPLICATION_JSON).content("""
                    {"question":"Who approves large withdrawals?","category":"operations"}
                    """)).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.detail").value("Advisor RAG requires the embedding integration."));
        }
    }

    @Test
    void advancedRagEndpointsReportMissingIntegrations() throws Exception {
        for (String endpoint : new String[]{"/basic", "/rewrite", "/expand", "/retrieve", "/rerank", "/ask"}) {
            String integration = endpoint.equals("/rewrite") || endpoint.equals("/expand") ? "chat" : "embedding";
            mvc.perform(post("/api/v1/ai/rag/advanced" + endpoint).contentType(MediaType.APPLICATION_JSON).content("""
                    {"question":"Who approves large withdrawals?"}
                    """)).andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.detail").value(containsString(integration)));
        }
    }

    @Test
    void etlPreviewWorksWithoutEmbeddingsAndIngestReportsTheMissingStore() throws Exception {
        var file = new MockMultipartFile("file", "rules.txt", "text/plain",
                "Dual approval is required.".getBytes(StandardCharsets.UTF_8));
        mvc.perform(multipart("/api/v1/ai/etl/preview").file(file)
                        .param("sourceId", "fictional-rules").param("category", "operations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks[0].text").value("Dual approval is required."));
        mvc.perform(multipart("/api/v1/ai/etl/ingest").file(file)
                        .param("sourceId", "fictional-rules").param("category", "operations"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value(
                        "No vector store is available. Enable the Lesson 8 embedding profile and configure its provider."));
    }

    @Test
    void devExposesOnlyTheLessonActuatorEndpoints() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/actuator/beans")).andExpect(status().isOk());
        mvc.perform(get("/actuator/conditions")).andExpect(status().isOk());
        mvc.perform(get("/actuator/env")).andExpect(status().isNotFound());
        mvc.perform(get("/actuator/configprops")).andExpect(status().isNotFound());
    }
}
