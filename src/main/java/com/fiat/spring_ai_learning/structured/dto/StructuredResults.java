package com.fiat.spring_ai_learning.structured.dto;

import java.util.List;

import com.fiat.spring_ai_learning.dto.TokenUsage;
import com.fiat.spring_ai_learning.structured.StructuredOutputMode;
import com.fiat.spring_ai_learning.structured.StructuredOutputType;
import com.fiat.spring_ai_learning.structured.model.ConceptExplanation;
import tools.jackson.databind.JsonNode;

public final class StructuredResults {

    private StructuredResults() {
    }

    public enum Status {
        PASS, FAIL, SKIPPED
    }

    public record Violation(String path, String code) {
    }

    public record Stage(Status status, List<Violation> violations) {

        public static Stage checked(List<Violation> violations) {
            return new Stage(violations.isEmpty() ? Status.PASS : Status.FAIL, List.copyOf(violations));
        }

        public static Stage failed(String code) {
            return checked(List.of(new Violation("$", code)));
        }

        public static Stage skipped() {
            return new Stage(Status.SKIPPED, List.of());
        }
    }

    public record Schema(StructuredOutputType outputType, String javaType, JsonNode schema) {
    }

    public record Format(StructuredOutputType outputType, String converter, String format, boolean hasSchema) {
    }

    public record Conversion<T>(StructuredOutputType outputType, Stage conversion, T value) {
    }

    public record Validation(StructuredOutputType outputType, Stage conversion, Stage structural,
                             Stage beanValidation, Stage semantic, boolean valid) {
    }

    public record Metadata(String model, TokenUsage usage, String finishReason, long latencyMs) {
    }

    public record Inference<T>(StructuredOutputMode mode, T value, Metadata metadata) {
    }

    public record Comparison(int modelInvocations, Inference<ConceptExplanation> prompt,
                             Inference<ConceptExplanation> nativeResult) {
    }
}
