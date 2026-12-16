package com.fiat.spring_ai_learning.structured.model;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record GroundedFinancialAnswer(
        @NotNull AnswerStatus status,
        @NotNull @Size(max = 1200) String answer,
        @NotNull @Size(max = 1) List<@NotBlank @Size(max = 80) String> sourceIds,
        @NotNull @Size(max = 5) List<@NotBlank @Size(max = 240) String> missingInformation) {

    public enum AnswerStatus {
        ANSWERED, INSUFFICIENT_INFORMATION
    }
}
