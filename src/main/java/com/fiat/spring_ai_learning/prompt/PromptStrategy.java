package com.fiat.spring_ai_learning.prompt;

public enum PromptStrategy {
    ZERO_SHOT(0),
    ONE_SHOT(1),
    FEW_SHOT(4);

    private final int exampleCount;

    PromptStrategy(int exampleCount) {
        this.exampleCount = exampleCount;
    }

    int exampleCount() {
        return exampleCount;
    }
}
