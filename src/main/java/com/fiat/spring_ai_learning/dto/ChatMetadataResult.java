package com.fiat.spring_ai_learning.dto;

public record ChatMetadataResult(String answer, String model, TokenUsage usage, String finishReason, long latencyMs) {
}
