package com.fiat.spring_ai_learning.embedding;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;

import io.micrometer.observation.ObservationRegistry;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.pgvector.PgVectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.util.Assert;
import org.springframework.web.server.ResponseStatusException;

@Configuration(proxyBeanMethods = false)
@Profile("embedding")
class EmbeddingConfig {

    @Bean
    EmbeddingModel lessonEmbeddingModel(
            @Value("${spring.ai.openai.embedding.base-url}") String baseUrl,
            @Value("${spring.ai.openai.embedding.api-key}") String apiKey,
            @Value("${spring.ai.openai.embedding.model}") String model,
            @Value("${spring.ai.openai.embedding.dimensions}") int dimensions,
            ObjectProvider<ObservationRegistry> observations,
            ObjectProvider<OpenAiHttpClientBuilderCustomizer> customizers) {
        Assert.hasText(apiKey, "Set EMBEDDING_API_KEY.");
        Assert.hasText(model, "Set EMBEDDING_MODEL.");
        Assert.isTrue(dimensions >= 1 && dimensions <= 16000,
                "EMBEDDING_DIMENSIONS must be between 1 and 16000.");
        URI uri = URI.create(baseUrl);
        Assert.isTrue(("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                        && uri.getHost() != null && uri.getUserInfo() == null && uri.getQuery() == null
                        && uri.getFragment() == null && !uri.getPath().replaceFirst("/+$", "").endsWith("/embeddings"),
                "EMBEDDING_BASE_URL must be an HTTP(S) API base URL without the /embeddings suffix.");

        var provider = OpenAiEmbeddingModel.builder()
                .options(OpenAiEmbeddingOptions.builder().baseUrl(baseUrl).apiKey(apiKey)
                        .model(model).dimensions(dimensions).encodingFormat(OpenAiEmbeddingOptions.EncodingFormat.FLOAT)
                        .timeout(Duration.ofSeconds(25)).maxRetries(0).build())
                .observationRegistry(observations.getIfUnique(() -> ObservationRegistry.NOOP))
                .httpClientBuilderCustomizers(customizers.orderedStream().toList())
                .build();
        return new CheckedEmbeddingModel(provider, dimensions);
    }

    @Bean
    @Profile("!vector-postgres")
    VectorStore simpleVectorStore(EmbeddingModel model) {
        return SimpleVectorStore.builder(model).build();
    }

    @Bean
    @Profile("vector-postgres")
    PgVectorStore postgresVectorStore(EmbeddingModel model,
            @Value("${spring.ai.openai.embedding.base-url}") String baseUrl,
            @Value("${spring.ai.openai.embedding.model}") String modelName,
            @Value("${VECTOR_DB_URL:jdbc:postgresql://127.0.0.1:5434/spring_ai_vectors}") String url,
            @Value("${VECTOR_DB_USER}") String username,
            @Value("${VECTOR_DB_PASSWORD}") String password) throws NoSuchAlgorithmException {
        int dimensions = model.dimensions();
        var jdbc = new JdbcTemplate(new DriverManagerDataSource(url, username, password));
        return PgVectorStore.builder(jdbc, model)
                .vectorTableName(vectorTableName(baseUrl, modelName, dimensions))
                .idType(PgVectorStore.PgIdType.TEXT)
                .dimensions(dimensions)
                .distanceType(PgVectorStore.PgDistanceType.COSINE_DISTANCE)
                .indexType(PgVectorStore.PgIndexType.NONE)
                .initializeSchema(true)
                .vectorTableValidationsEnabled(true)
                .build();
    }

    // Each configured embedding space has its own persistent table.
    static String vectorTableName(String baseUrl, String modelName, int dimensions) throws NoSuchAlgorithmException {
        String identity = baseUrl.replaceFirst("/+$", "") + "\n" + modelName + "\n" + dimensions;
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(identity.getBytes(StandardCharsets.UTF_8));
        return "lesson08_" + HexFormat.of().formatHex(digest, 0, 24);
    }

    private record CheckedEmbeddingModel(OpenAiEmbeddingModel provider, int dimensions) implements EmbeddingModel {

        @Override
        public float[] embed(Document document) {
            return embed(document.getText());
        }

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
            var response = provider.call(request);
            var results = response.getResults().stream().sorted(Comparator.comparingInt(Embedding::getIndex)).toList();
            if (results.size() != request.getInstructions().size()) {
                throw invalidEmbedding("The provider returned an unexpected number of embeddings.");
            }
            for (int index = 0; index < results.size(); index++) {
                var result = results.get(index);
                if (result.getIndex() != index || result.getOutput().length != dimensions) {
                    throw invalidEmbedding("The provider returned an unexpected embedding index or dimension.");
                }
                double squaredNorm = 0;
                for (float value : result.getOutput()) {
                    if (!Float.isFinite(value)) {
                        throw invalidEmbedding("The provider returned a non-finite embedding value.");
                    }
                    squaredNorm += (double) value * value;
                }
                if (squaredNorm == 0) {
                    throw invalidEmbedding("Cosine similarity is undefined for a zero vector.");
                }
            }
            return new EmbeddingResponse(results, response.getMetadata());
        }

        private static ResponseStatusException invalidEmbedding(String detail) {
            return new ResponseStatusException(HttpStatus.BAD_GATEWAY, detail);
        }
    }
}
