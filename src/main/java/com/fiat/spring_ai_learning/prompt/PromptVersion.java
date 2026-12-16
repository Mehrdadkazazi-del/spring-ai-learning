package com.fiat.spring_ai_learning.prompt;

public enum PromptVersion {
    V1("assistant-v1.st"),
    V2("assistant-v2.st");

    private final String resourceName;

    PromptVersion(String resourceName) {
        this.resourceName = resourceName;
    }

    String resourceName() {
        return resourceName;
    }
}
