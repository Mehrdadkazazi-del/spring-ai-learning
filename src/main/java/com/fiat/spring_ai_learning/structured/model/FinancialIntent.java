package com.fiat.spring_ai_learning.structured.model;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record FinancialIntent(
        @NotNull FinancialIntentType intent,
        @NotNull FinancialOperation operation,
        @NotNull TransactionStatus status,
        @NotNull TimeRange timeRange,
        @NotNull @Size(max = 4) List<@NotNull Metric> requestedMetrics,
        @NotNull Boolean clarificationRequired,
        @Schema(nullable = true) @Size(max = 240) String clarificationQuestion) {

    public enum FinancialIntentType {
        TRANSACTION_STATISTICS, BUSINESS_RULES, GENERAL_QUESTION, UNKNOWN
    }

    public enum FinancialOperation {
        DEPOSIT, WITHDRAWAL, TRANSFER, UNKNOWN
    }

    public enum TransactionStatus {
        SUCCESSFUL, FAILED, PENDING, ALL, UNKNOWN
    }

    public enum TimeRange {
        TODAY, YESTERDAY, LAST_7_DAYS, LAST_30_DAYS, UNSPECIFIED
    }

    public enum Metric {
        COUNT, TOTAL_AMOUNT, AVERAGE_AMOUNT, SUCCESS_RATE
    }
}
