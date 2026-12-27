package com.fiat.spring_ai_learning.rag.advanced;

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
import jakarta.validation.constraints.Size;
import org.springframework.ai.document.Document;

final class AdvancedRagDtos {

    static final int MAX_QUERY_LENGTH = 2000;
    private static final int MAX_TOP_K = 10;
    private static final int MAX_VARIANTS = 5;

    private AdvancedRagDtos() {
    }

    record RewriteRequest(@NotBlank @Size(max = MAX_QUERY_LENGTH) String question) {
    }

    record ExpandRequest(@NotBlank @Size(max = MAX_QUERY_LENGTH) String question,
                         @Min(1) @Max(MAX_VARIANTS) @Digits(integer = 1, fraction = 0) BigDecimal numberOfQueries) {
    }

    record BasicRequest(@NotBlank @Size(max = MAX_QUERY_LENGTH) String question,
                        @Min(1) @Max(MAX_TOP_K) @Digits(integer = 2, fraction = 0) BigDecimal topK,
                        @DecimalMin("0") @DecimalMax("1") BigDecimal similarityThreshold,
                        Boolean allowEmptyContext) {
    }

    record RetrieveRequest(@NotBlank @Size(max = MAX_QUERY_LENGTH) String question,
                           @Min(1) @Max(MAX_TOP_K) @Digits(integer = 2, fraction = 0) BigDecimal topK,
                           @DecimalMin("0") @DecimalMax("1") BigDecimal similarityThreshold,
                           @Min(1) @Max(MAX_VARIANTS) @Digits(integer = 1, fraction = 0) BigDecimal numberOfQueries) {
    }

    record RerankRequest(@NotBlank @Size(max = MAX_QUERY_LENGTH) String question,
                         @Min(1) @Max(MAX_TOP_K) @Digits(integer = 2, fraction = 0) BigDecimal topK,
                         @DecimalMin("0") @DecimalMax("1") BigDecimal similarityThreshold) {
    }

    record AskRequest(@NotBlank @Size(max = MAX_QUERY_LENGTH) String question,
                      @Min(1) @Max(MAX_TOP_K) @Digits(integer = 2, fraction = 0) BigDecimal topK,
                      @DecimalMin("0") @DecimalMax("1") BigDecimal similarityThreshold,
                      Boolean enableRewrite, Boolean enableExpansion, Boolean enableReranking,
                      @Min(1) @Max(MAX_VARIANTS) @Digits(integer = 1, fraction = 0) BigDecimal numberOfQueries,
                      @Min(1) @Max(MAX_TOP_K) @Digits(integer = 2, fraction = 0) BigDecimal finalTopK,
                      Boolean allowEmptyContext) {
    }

    record RewriteResult(String originalQuestion, String rewrittenQuestion, long latencyMs) {
    }

    record ExpansionResult(String originalQuestion, List<String> expandedQueries, long latencyMs) {
    }

    record RetrievedDocument(String id, String text, Map<String, Object> metadata, Double score) {

        static RetrievedDocument from(Document document) {
            return new RetrievedDocument(document.getId(), document.getText(), document.getMetadata(),
                    document.getScore());
        }
    }

    record QueryDocuments(String query, List<RetrievedDocument> documents) {
    }

    record RetrievalResult(String originalQuestion, List<String> effectiveQueries,
                           List<QueryDocuments> retrievedDocumentsPerQuery, List<RetrievedDocument> combinedDocuments,
                           int duplicateCount, long retrievalLatencyMs) {
    }

    record RankedDocument(RetrievedDocument document, double rerankingScore) {
    }

    record RerankingResult(String originalQuestion, List<RetrievedDocument> before, List<RankedDocument> after,
                           long retrievalLatencyMs, long rerankingLatencyMs) {
    }

    record Answer(String originalQuestion, String answer, List<RetrievedDocument> retrievedDocuments,
                  Integer retrievedDocumentCount, String model, TokenUsage usage, long totalLatencyMs) {
    }
}
