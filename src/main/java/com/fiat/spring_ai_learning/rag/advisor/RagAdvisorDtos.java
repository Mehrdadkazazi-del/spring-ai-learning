package com.fiat.spring_ai_learning.rag.advisor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.fiat.spring_ai_learning.dto.TokenUsage;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.springframework.ai.document.Document;

final class RagAdvisorDtos {

    private static final String METADATA_VALUE = "[\\p{L}\\p{N}][\\p{L}\\p{M}\\p{N} ._-]*";

    private RagAdvisorDtos() {
    }

    record AskRequest(@NotBlank @Size(max = 2000) String question,
                      @Min(1) @Max(10) @Digits(integer = 2, fraction = 0) BigDecimal topK,
                      @DecimalMin("0") @DecimalMax("1") BigDecimal similarityThreshold) {

        int effectiveTopK() {
            return topK == null ? RagAdvisorConfig.DEFAULT_TOP_K : topK.intValueExact();
        }

        double effectiveSimilarityThreshold() {
            return similarityThreshold == null ? RagAdvisorConfig.DEFAULT_SIMILARITY_THRESHOLD
                    : similarityThreshold.doubleValue();
        }
    }

    record DefaultRequest(@NotBlank @Size(max = 2000) String question) {
    }

    record FilterRequest(@NotBlank @Size(max = 2000) String question,
                         @Size(max = 80) @Pattern(regexp = METADATA_VALUE) String category,
                         @Size(max = 120) @Pattern(regexp = METADATA_VALUE) String sourceId,
                         @Min(1) @Max(10) @Digits(integer = 2, fraction = 0) BigDecimal topK,
                         @DecimalMin("0") @DecimalMax("1") BigDecimal similarityThreshold) {
    }

    record RetrievedDocument(String id, String text, Map<String, Object> metadata, Double score) {

        static RetrievedDocument from(Document document) {
            return new RetrievedDocument(document.getId(), document.getText(), document.getMetadata(),
                    document.getScore());
        }
    }

    record Answer(String question, String answer, String model, TokenUsage usage, long totalLatencyMs,
                  List<RetrievedDocument> retrievedDocuments, Integer retrievedDocumentCount) {
    }
}
