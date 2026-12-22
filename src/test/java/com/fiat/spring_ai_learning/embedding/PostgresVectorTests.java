package com.fiat.spring_ai_learning.embedding;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfSystemProperty(named = "postgres.vector.tests", matches = "true")
@SpringBootTest(properties = {
        "EMBEDDING_BASE_URL=https://embeddings.example.invalid/gateway/v1",
        "EMBEDDING_API_KEY=embedding-test-key",
        "EMBEDDING_MODEL=embedding-test-model",
        "EMBEDDING_DIMENSIONS=3"
})
@ActiveProfiles({"embedding", "vector-postgres"})
@Import(EmbeddingEndpointsTests.FakeEmbeddings.class)
class PostgresVectorTests {

    @Autowired private PgVectorStore store;

    @Test
    void initializesSchemaAndStoresSearchableVectorsWithExplicitDimensions() throws Exception {
        String withdrawalId = UUID.randomUUID().toString();
        String settlementId = UUID.randomUUID().toString();
        var request = SearchRequest.builder().query("send my balance to a bank")
                .topK(1).similarityThreshold(0.9).build();
        try {
            store.add(List.of(
                    new Document(withdrawalId, "withdrawal", Map.of("source", "fictional")),
                    new Document(settlementId, "settlement", Map.of("source", "fictional"))));
            JdbcTemplate jdbc = store.<JdbcTemplate>getNativeClient().orElseThrow();
            String table = EmbeddingConfig.vectorTableName(
                    "https://embeddings.example.invalid/gateway/v1", "embedding-test-model", 3);
            Integer dimensions = jdbc.queryForObject("SELECT vector_dims(embedding) FROM public."
                    + table + " WHERE id = ?", Integer.class, withdrawalId);
            assertThat(dimensions).isEqualTo(3);
            assertThat(store.similaritySearch(request)).singleElement().satisfies(hit -> {
                assertThat(hit.getId()).isEqualTo(withdrawalId);
                assertThat(hit.getMetadata()).containsEntry("source", "fictional");
                assertThat(hit.getScore()).isEqualTo(1.0);
            });
            assertThatThrownBy(() -> store.add(List.of(new Document(withdrawalId, "bad dimensions", Map.of()))))
                    .hasMessageContaining("dimension");
            store.add(List.of(new Document(withdrawalId, "deposit", Map.of("source", "fictional"))));
            assertThat(store.similaritySearch(request)).isEmpty();
        } finally {
            store.delete(List.of(withdrawalId, settlementId));
        }
    }
}
