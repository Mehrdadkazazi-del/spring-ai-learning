package com.fiat.spring_ai_learning.etl;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "fiat.etl.chunk-size=32")
class DocumentEtlEndpointsTests {

    private static final String BASE_PATH = "/api/v1/ai/etl";
    private static final Path SAMPLES = Path.of("docs", "samples");

    @Autowired private WebApplicationContext context;
    @Autowired private ObjectMapper json;
    @Autowired private RecordingStore store;

    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        store.writes.clear();
        store.unavailable = false;
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void splitsTxtAndPreservesMetadataWithStableIdsWithoutWritingToTheStore() throws Exception {
        var file = upload("fiat-withdrawal-rules.txt", Files.readAllBytes(SAMPLES.resolve("fiat-withdrawal-rules.txt")));
        var response = request("/preview", file).andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks[0].metadata.source").value("fiat-withdrawal-rules.txt"))
                .andExpect(jsonPath("$.chunks[0].metadata.charset").value("UTF-8"))
                .andExpect(jsonPath("$.chunks[0].metadata.fileName").value("fiat-withdrawal-rules.txt"))
                .andExpect(jsonPath("$.chunks[0].metadata.sourceId").value("fiat-rules"))
                .andExpect(jsonPath("$.chunks[0].metadata.category").value("operations"))
                .andExpect(jsonPath("$.chunks[0].metadata.page_number").doesNotExist())
                .andReturn();
        var chunks = json.readTree(response.getResponse().getContentAsByteArray()).get("chunks");
        assertThat(chunks.size()).isGreaterThan(1);
        for (int index = 0; index < chunks.size(); index++) {
            assertThat(chunks.get(index).at("/metadata/chunkIndex").asInt()).isEqualTo(index);
        }
        var repeat = request("/preview", file).andExpect(status().isOk()).andReturn();
        assertThat(json.readTree(repeat.getResponse().getContentAsByteArray()).get("chunks")).isEqualTo(chunks);

        var updatedFile = text("fiat-withdrawal-rules.txt", "Updated withdrawal rules.");
        var updated = request("/preview", updatedFile).andExpect(status().isOk()).andReturn();
        assertThat(json.readTree(updated.getResponse().getContentAsByteArray()).at("/chunks/0/id").asString())
                .isNotEqualTo(chunks.at("/0/id").asString());
        assertThat(store.writes).isEmpty();
    }

    @Test
    void extractsPdfPagesAndKeepsTheirPageNumbersOnEveryChunk() throws Exception {
        var file = upload("fiat-settlement-rules.pdf", Files.readAllBytes(SAMPLES.resolve("fiat-settlement-rules.pdf")));
        var response = request("/preview", file).andExpect(status().isOk())
                .andExpect(jsonPath("$.chunks[0].metadata.file_name").value("fiat-settlement-rules.pdf"))
                .andReturn();
        var chunks = json.readTree(response.getResponse().getContentAsByteArray()).get("chunks");
        var firstPage = new StringBuilder();
        var secondPage = new StringBuilder();
        for (var chunk : chunks) {
            int page = chunk.at("/metadata/page_number").asInt();
            assertThat(page).isIn(1, 2);
            (page == 1 ? firstPage : secondPage).append(' ').append(chunk.get("text").asString());
        }
        assertThat(firstPage.toString()).containsPattern("standard\\s+settlement\\s+batch");
        assertThat(secondPage.toString()).containsPattern("unreconciled\\s+balance");
        assertThat(store.writes).isEmpty();
    }

    @Test
    void ingestionWritesThePreviewedChunkAndReturnsItsCount() throws Exception {
        var file = text("rules.txt", "Dual approval is required.");
        var preview = request("/preview", file).andExpect(status().isOk()).andReturn();
        String id = json.readTree(preview.getResponse().getContentAsByteArray()).at("/chunks/0/id").asString();
        assertThat(store.writes).isEmpty();

        request("/ingest", file).andExpect(status().isOk()).andExpect(jsonPath("$.ingestedChunks").value(1));
        assertThat(store.writes).singleElement().satisfies(chunks ->
                assertThat(chunks).singleElement().satisfies(chunk -> {
                    assertThat(chunk.getId()).isEqualTo(id);
                    assertThat(chunk.getText()).isEqualTo("Dual approval is required.");
                    assertThat(chunk.getMetadata()).containsEntry("sourceId", "fiat-rules");
                }));
    }

    @Test
    void unavailableStorageReturnsServiceUnavailable() throws Exception {
        store.unavailable = true;
        request("/ingest", text("rules.txt", "Dual approval is required.")).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.detail").value("The vector store is unavailable."));
    }

    @Test
    void rejectsUnsupportedEmptyCorruptAndOversizedUploads() throws Exception {
        request("/preview", text("rules.csv", "data")).andExpect(status().isUnsupportedMediaType());
        request("/preview", text("rules.txt", "")).andExpect(status().isBadRequest());
        request("/preview", text("rules.txt", " \n\t")).andExpect(status().isBadRequest());
        request("/ingest", upload("rules.txt", new byte[]{(byte) 0xC3, 0x28})).andExpect(status().isBadRequest());
        request("/preview", text("rules.txt", "prefix\0suffix")).andExpect(status().isBadRequest());
        request("/preview", text("rules.pdf", "%PDF-1.4\nbroken\n%%EOF")).andExpect(status().isBadRequest());
        request("/preview", upload("rules.txt", new byte[2 * 1024 * 1024 + 1])).andExpect(status().is(413));
        assertThat(store.writes).isEmpty();
    }

    @Test
    void rejectsFilesThatWouldExceedTheChunkLimitWithoutStoringPartialResults() throws Exception {
        request("/ingest", text("rules.txt", " approval".repeat(4000)))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.detail").value("The document generates more than 100 chunks."));
        assertThat(store.writes).isEmpty();
    }

    @Test
    void requiresBothMultipartMetadataFieldsAndAFile() throws Exception {
        mvc.perform(multipart(BASE_PATH + "/preview").file(text("rules.txt", "Sample")).param("category", "operations"))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(BASE_PATH + "/preview").file(text("rules.txt", "Sample"))
                        .param("sourceId", "fiat-rules").param("category", " "))
                .andExpect(status().isBadRequest());
        mvc.perform(multipart(BASE_PATH + "/preview").param("sourceId", "fiat-rules").param("category", "operations"))
                .andExpect(status().isBadRequest());
        assertThat(store.writes).isEmpty();
    }

    private ResultActions request(String path, MockMultipartFile file) throws Exception {
        return mvc.perform(multipart(BASE_PATH + path).file(file)
                .param("sourceId", "fiat-rules").param("category", "operations"));
    }

    private static MockMultipartFile text(String fileName, String text) {
        return upload(fileName, text.getBytes(StandardCharsets.UTF_8));
    }

    private static MockMultipartFile upload(String fileName, byte[] bytes) {
        return new MockMultipartFile("file", fileName, "application/octet-stream", bytes);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestStoreConfig {
        @Bean
        RecordingStore recordingStore() {
            return new RecordingStore();
        }
    }

    static class RecordingStore implements VectorStore {
        private final List<List<Document>> writes = new ArrayList<>();
        private boolean unavailable;

        @Override
        public void add(List<Document> documents) {
            if (unavailable) {
                throw new DataAccessResourceFailureException("database unavailable");
            }
            writes.add(List.copyOf(documents));
        }

        @Override
        public void delete(List<String> ids) {
            throw new AssertionError("Unexpected vector store deletion");
        }

        @Override
        public void delete(Filter.Expression filter) {
            throw new AssertionError("Unexpected vector store deletion");
        }

        @Override
        public List<Document> similaritySearch(SearchRequest request) {
            throw new AssertionError("Unexpected vector store search");
        }
    }
}
