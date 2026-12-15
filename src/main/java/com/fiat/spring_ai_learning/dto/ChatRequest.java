package com.fiat.spring_ai_learning.dto;

public record ChatRequest(String message) {

    public static final int MAX_MESSAGE_LENGTH = 10_000;
}
