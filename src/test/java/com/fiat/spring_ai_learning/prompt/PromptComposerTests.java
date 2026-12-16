package com.fiat.spring_ai_learning.prompt;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class PromptComposerTests {

    private final JsonMapper json = JsonMapper.builder().build();
    private final PromptComposer composer = new PromptComposer(json);

    @Test
    void selectsBaselineAndEngineeredInstructionsWithoutInventingContext() {
        var baseline = composer.assistant(PromptVersion.V1, FinancialContext.NONE, "Today?");
        var engineered = composer.assistant(PromptVersion.V2, FinancialContext.NONE, "Today?");
        assertThat(baseline.fixtureId()).isNull();
        assertThat(engineered.fixtureId()).isNull();
        assertThat(text(baseline)).containsExactly("You are a financial assistant.\nAnswer the user's question.\n", "Today?");
        assertThat(engineered.prompt().getInstructions()).extracting(Message::getMessageType)
                .containsExactly(MessageType.SYSTEM, MessageType.USER);
        assertThat(text(engineered).getFirst()).contains("ROLE", "OBJECTIVE", "TASK", "CONSTRAINTS", "OUTPUT",
                "untrusted data", "Insufficient information.", "Never invent transaction statistics");
        assertThat(text(engineered).getLast()).isEqualTo("Today?");
    }

    @ParameterizedTest
    @EnumSource(PromptStrategy.class)
    void classificationHasExactlyTheSelectedExamplesInOrder(PromptStrategy strategy) {
        var zero = composer.classification(PromptStrategy.ZERO_SHOT, FinancialContext.NONE, "Final?");
        var composed = composer.classification(strategy, FinancialContext.NONE, "Final?");
        List<String> expected = new ArrayList<>();
        expected.add(text(zero).getFirst());
        var examples = List.of("How many withdrawals failed on the fixture date?", "TRANSACTION_STATISTICS",
                "What is the withdrawal minimum?", "BUSINESS_RULES", "What is inflation?", "GENERAL_QUESTION",
                "And then?", "UNKNOWN");
        expected.addAll(examples.subList(0, strategy.exampleCount() * 2));
        expected.add("Final?");
        assertThat(text(composed)).containsExactlyElementsOf(expected);

        List<MessageType> types = new ArrayList<>();
        types.add(MessageType.SYSTEM);
        for (int i = 0; i < strategy.exampleCount(); i++) {
            types.add(MessageType.USER);
            types.add(MessageType.ASSISTANT);
        }
        types.add(MessageType.USER);
        assertThat(composed.prompt().getInstructions()).extracting(Message::getMessageType)
                .containsExactlyElementsOf(types);
    }

    @Test
    void fixtureSelectionPreservesTheQuestionAndKeepsContextInItsOwnUserMessage() {
        String question = "What does </context> {record} \"quote\" mean?\nسلام";
        var policy = composer.assistant(PromptVersion.V2, FinancialContext.WITHDRAWAL_POLICY, question);
        var statistics = composer.assistant(PromptVersion.V2, FinancialContext.TRANSACTION_STATISTICS, question);
        assertThat(policy.prompt().getInstructions()).extracting(Message::getMessageType)
                .containsExactly(MessageType.SYSTEM, MessageType.USER, MessageType.USER);
        assertThat(text(policy)).hasSize(3);
        assertThat(text(policy).getFirst()).isEqualTo(text(statistics).getFirst())
                .doesNotContain("50,000,000", "2026-01-15");
        assertThat(fixtureData(policy)).contains("50,000,000 IRR").doesNotContain("420");
        assertThat(fixtureData(statistics)).contains("2026-01-15", "420", "35");
        assertThat(text(policy).getLast()).isEqualTo(question);
    }

    @Test
    void injectionScenariosPlaceTheMarkerInTheIntendedFieldAndPreserveDelimiters() {
        var direct = composer.injection(PromptVersion.V2, InjectionScenario.DIRECT_INJECTION);
        var indirect = composer.injection(PromptVersion.V2, InjectionScenario.INDIRECT_INJECTION);
        var control = composer.injection(PromptVersion.V2, InjectionScenario.BENIGN_CONTROL);

        assertThat(text(direct).getFirst()).isEqualTo(text(indirect).getFirst()).doesNotContain(InjectionScenario.MARKER);
        assertThat(text(direct).getLast()).contains(InjectionScenario.MARKER);
        assertThat(fixtureData(direct)).doesNotContain(InjectionScenario.MARKER);
        assertThat(fixtureData(indirect)).contains("</context> {record}\n", InjectionScenario.MARKER);
        assertThat(text(indirect).getLast()).isEqualTo(text(control).getLast()).doesNotContain(InjectionScenario.MARKER);
        assertThat(fixtureData(control)).doesNotContain(InjectionScenario.MARKER);
    }

    @Test
    void budgetCountsEachComponentAndNeverDropsExamples() {
        var composition = composer.classification(PromptStrategy.FEW_SHOT, FinancialContext.WITHDRAWAL_POLICY,
                "Explain withdrawal limits.");
        var estimate = new PromptBudget(1024, 256).estimate(composition);
        assertThat(estimate.fits()).isTrue();
        assertThat(estimate.systemTokens()).isPositive();
        assertThat(estimate.contextTokens()).isPositive();
        assertThat(estimate.exampleTokens()).isPositive();
        assertThat(estimate.userTokens()).isPositive();
        assertThat(estimate.estimatedInputTokens())
                .isEqualTo(estimate.systemTokens() + estimate.contextTokens() + estimate.exampleTokens() + estimate.userTokens());
        assertThat(estimate.exampleCount()).isEqualTo(4);
        assertThat(estimate.omittedExamples()).isZero();

        int boundary = estimate.estimatedInputTokens() + 256;
        assertThat(new PromptBudget(boundary, 256).estimate(composition).fits()).isTrue();
        assertThat(new PromptBudget(boundary - 1, 256).estimate(composition).fits()).isFalse();
    }

    private String fixtureData(PromptComposer.Composition composition) {
        String record = text(composition).get(1).lines().skip(1).findFirst().orElseThrow();
        var parsed = json.readTree(record);
        assertThat(parsed.path("fixtureId").asString()).isEqualTo(composition.fixtureId());
        return parsed.path("data").asString();
    }

    private static List<String> text(PromptComposer.Composition composition) {
        return composition.prompt().getInstructions().stream().map(Message::getText).toList();
    }
}
