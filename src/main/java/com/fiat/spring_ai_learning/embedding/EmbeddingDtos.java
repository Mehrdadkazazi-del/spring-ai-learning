package com.fiat.spring_ai_learning.embedding;

import java.util.List;
import java.util.Map;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

final class EmbeddingDtos {

    private EmbeddingDtos() {
    }

    record EmbedRequest(@NotBlank @Size(max = 2000) String text) {
    }

    record CompareRequest(@NotBlank @Size(max = 2000) String text1,
                          @NotBlank @Size(max = 2000) String text2) {
    }

    record IndexRequest(@NotNull @Size(min = 1, max = 10) List<@NotNull @Valid DocumentInput> documents) {
    }

    record DocumentInput(@NotBlank @Pattern(regexp = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}") String id,
                         @NotBlank @Size(max = 2000) String text,
                         @NotNull @Valid Metadata metadata) {
    }

    record Metadata(@NotBlank @Size(max = 80) String category, @NotBlank @Size(max = 120) String source) {
    }

    record SearchInput(@NotBlank @Size(max = 2000) String query,
                       @NotNull @Min(1) @Max(10) Integer topK,
                       @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double similarityThreshold) {
    }

    record VectorResult(String model, int dimensions, float[] vector) {
    }

    record Comparison(int dimensions, double cosineSimilarity) {
    }

    record IndexedDocuments(List<String> ids) {
    }

    record SearchHit(String id, String text, Map<String, Object> metadata, Double score) {
    }
}
