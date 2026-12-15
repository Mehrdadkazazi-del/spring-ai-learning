package com.fiat.spring_ai_learning.dto;

public record TokenUsage(Integer promptTokens, Integer completionTokens, Integer totalTokens) {
}
