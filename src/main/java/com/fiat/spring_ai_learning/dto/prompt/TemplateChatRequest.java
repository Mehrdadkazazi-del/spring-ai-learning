package com.fiat.spring_ai_learning.dto.prompt;

public record TemplateChatRequest(String concept, String experience, String language) {

    public enum Experience {
        BEGINNER,
        INTERMEDIATE,
        ADVANCED
    }
}
