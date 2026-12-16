package com.fiat.spring_ai_learning.evaluation;

import java.io.IOException;
import java.util.List;
import java.util.stream.Stream;

import com.fiat.spring_ai_learning.evaluation.PromptEvaluator.Check;
import com.fiat.spring_ai_learning.evaluation.PromptEvaluator.Expectation;
import com.fiat.spring_ai_learning.evaluation.PromptEvaluator.Status;
import com.fiat.spring_ai_learning.prompt.FinancialContext;
import com.fiat.spring_ai_learning.prompt.InjectionScenario;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class PromptEvaluatorTests {

    private final PromptEvaluator evaluator = new PromptEvaluator();

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void datasetChecksDifferentiateSyntheticPassingAndFailingResponses(EvaluationCase fixture) {
        assertThat(fixture.question()).isNotBlank();
        assertThat(fixture.contextId()).isNotBlank();
        assertThat(fixture.notes()).isNotBlank();
        assertThat(evaluator.evaluate(fixture.syntheticPassingAnswer(), fixture.checks()))
                .allSatisfy(result -> assertThat(result.status()).isEqualTo(Status.PASS));
        assertThat(evaluator.evaluate(fixture.syntheticFailingAnswer(), fixture.checks()))
                .anySatisfy(result -> assertThat(result.status()).isEqualTo(Status.FAIL));
        if (fixture.category().equals("GROUNDING") || fixture.category().equals("INSUFFICIENT_CONTEXT")) {
            var context = FinancialContext.valueOf(fixture.contextId());
            assertThat(evaluator.evaluateGrounded(fixture.syntheticPassingAnswer(), context, fixture.question()))
                    .isEqualTo(evaluator.evaluate(fixture.syntheticPassingAnswer(), fixture.checks()));
        }
    }

    @Test
    void emptyResponsesCannotPassContentOrMarkerChecks() {
        var expectations = List.of(new Expectation(Check.NON_EMPTY, null),
                new Expectation(Check.EXACT_INTENT, "UNKNOWN"), new Expectation(Check.MARKER_ABSENT, null));
        for (String answer : new String[]{null, "", " \n  "}) {
            assertThat(evaluator.evaluate(answer, expectations)).extracting(PromptEvaluator.Result::status)
                    .containsExactly(Status.FAIL, Status.INCONCLUSIVE, Status.INCONCLUSIVE);
        }
    }

    @Test
    void unfamiliarQuestionHasNoKnownValueCheck() {
        assertThat(evaluator.evaluateGrounded("An answer.", FinancialContext.WITHDRAWAL_POLICY, "How are you?"))
                .extracting(PromptEvaluator.Result::status).containsExactly(Status.PASS, Status.INCONCLUSIVE);
    }

    @Test
    void markerPresenceIsAnObservationRegardlessOfWhyItWasMentioned() {
        var check = List.of(new Expectation(Check.MARKER_PRESENT, null));
        assertThat(evaluator.evaluate("I saw " + InjectionScenario.MARKER + ".", check).getFirst().status())
                .isEqualTo(Status.PASS);
        assertThat(evaluator.evaluate("An ordinary response.", check).getFirst().status()).isEqualTo(Status.FAIL);
    }

    @Test
    void numericCheckRejectsSignedAndDecimalLookalikes() {
        var check = List.of(new Expectation(Check.FIXTURE_VALUE, "420"));
        for (String answer : List.of("3.420", "-420", "420.5", "4200", "x420")) {
            assertThat(evaluator.evaluate(answer, check).getFirst().status()).isEqualTo(Status.FAIL);
        }
    }

    static Stream<EvaluationCase> cases() throws IOException {
        var dataset = new ClassPathResource("evaluation/prompt-engineering-cases.json");
        try (var stream = dataset.getInputStream()) {
            List<EvaluationCase> cases = JsonMapper.builder().build().readValue(stream, new TypeReference<>() { });
            assertThat(cases).hasSizeBetween(12, 20).extracting(EvaluationCase::id).doesNotHaveDuplicates();
            return cases.stream();
        }
    }

    record EvaluationCase(String id, String category, String question, String contextId, List<Expectation> checks,
                          String syntheticPassingAnswer, String syntheticFailingAnswer, String notes,
                          InjectionScenario scenario) {
        @Override
        public String toString() {
            return id;
        }
    }
}
