package com.fiat.spring_ai_learning.dto.prompt;

public record RoleChatRequest(String role, String message) {

    public enum Role {
        JAVA_MENTOR,
        DATABASE_EXPERT,
        SYSTEM_DESIGN_INTERVIEWER,
        FINANCIAL_ASSISTANT
    }
}
