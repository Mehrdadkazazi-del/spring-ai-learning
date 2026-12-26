package com.fiat.spring_ai_learning.rag;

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

final class RagDtos {

    private RagDtos() {
    }

    record Request(@NotBlank @Size(max = 2000) String question,
                   @Min(1) @Max(10) @Digits(integer = 2, fraction = 0) BigDecimal topK,
                   @DecimalMin("0") @DecimalMax("1") BigDecimal similarityThreshold) {

        Request {
            topK = topK == null ? BigDecimal.valueOf(3) : topK;
            similarityThreshold = similarityThreshold == null ? BigDecimal.valueOf(0.5) : similarityThreshold;
        }
    }

    record RetrievedDocument(String id, String text, Map<String, Object> metadata, Double score) {

        static RetrievedDocument from(Document document) {
            return new RetrievedDocument(document.getId(), document.getText(), document.getMetadata(),
                    document.getScore());
        }
    }

    record Preview(String question, List<RetrievedDocument> retrievedDocuments, String context,
                   String systemPrompt, String userPrompt) {
    }

    record RetrievedSource(String reference, String id, Map<String, Object> metadata, Double score) {
    }

    record Answer(String question, String answer, List<RetrievedSource> retrievedSources, int retrievedDocumentCount,
                  String model, TokenUsage usage, long retrievalLatencyMs, long generationLatencyMs,
                  long totalLatencyMs) {
    }
}
