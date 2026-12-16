package com.fiat.spring_ai_learning.prompt;

import com.fiat.spring_ai_learning.prompt.PromptComposer.Composition;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.tokenizer.JTokkitTokenCountEstimator;
import org.springframework.ai.tokenizer.TokenCountEstimator;

public final class PromptBudget {

    private final TokenCountEstimator estimator = new JTokkitTokenCountEstimator();
    private final int applicationBudget;
    private final int reservedOutputTokens;

    public PromptBudget(int applicationBudget, int reservedOutputTokens) {
        if (reservedOutputTokens <= 0 || reservedOutputTokens >= applicationBudget) {
            throw new IllegalArgumentException("The Lesson 04 output reservation must be positive and below the budget.");
        }
        this.applicationBudget = applicationBudget;
        this.reservedOutputTokens = reservedOutputTokens;
    }

    public Estimate estimate(Composition composition) {
        var messages = composition.prompt().getInstructions();
        int system = estimator.estimate(messages.getFirst().getText());
        int firstExample = composition.fixtureId() == null ? 1 : 2;
        int context = firstExample == 2 ? estimator.estimate(messages.get(1).getText()) : 0;
        int examples = messages.subList(firstExample, messages.size() - 1).stream()
                .mapToInt(message -> estimator.estimate(message.getText())).sum();
        int user = estimator.estimate(messages.getLast().getText());
        int characters = messages.stream().map(Message::getText).mapToInt(String::length).sum();
        int total = system + context + examples + user;
        return new Estimate(characters, system, examples, context, user, total, reservedOutputTokens,
                applicationBudget, total <= applicationBudget - reservedOutputTokens, composition.exampleCount(),
                0, "JTokkitTokenCountEstimator (CL100K_BASE, message text only)");
    }

    public record Estimate(int inputCharacters, int systemTokens, int exampleTokens, int contextTokens,
                           int userTokens, int estimatedInputTokens, int reservedOutputTokens,
                           int applicationBudget, boolean fits, int exampleCount, int omittedExamples,
                           String estimator) {
    }
}
