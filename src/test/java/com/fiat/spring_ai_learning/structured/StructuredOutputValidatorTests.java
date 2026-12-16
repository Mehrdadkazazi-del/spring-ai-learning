package com.fiat.spring_ai_learning.structured;

import java.io.InputStream;
import java.util.List;
import java.util.stream.Stream;

import com.fiat.spring_ai_learning.prompt.FinancialContext;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Stage;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Status;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Violation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;

class StructuredOutputValidatorTests {

    private static final ValidatorFactory FACTORY = Validation.buildDefaultValidatorFactory();
    private static final StructuredOutputLab LAB =
            new StructuredOutputLab(JsonMapper.shared(), new StructuredOutputValidator(FACTORY.getValidator()));

    @AfterAll
    static void closeValidator() {
        FACTORY.close();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("cases")
    void validatesSyntheticModelOutputs(EvaluationCase example) {
        String source = example.contextId() == null ? null : example.contextId().fixtureId();
        var report = LAB.validate(example.outputType(), example.raw(), source);
        var expected = example.expected();
        assertThat(report.conversion().status()).isEqualTo(expected.conversion());
        assertThat(report.structural().status()).isEqualTo(expected.structural());
        assertThat(report.beanValidation().status()).isEqualTo(expected.beanValidation());
        assertThat(report.semantic().status()).isEqualTo(expected.semantic());
        var stages = List.of(report.conversion(), report.structural(), report.beanValidation(), report.semantic());
        assertThat(report.valid()).isEqualTo(stages.stream().noneMatch(stage -> stage.status() == Status.FAIL));
        if (example.code() != null) {
            assertThat(stages.stream().map(Stage::violations).flatMap(List::stream).map(Violation::code))
                    .contains(example.code());
        }
    }

    static Stream<EvaluationCase> cases() throws Exception {
        try (InputStream data = StructuredOutputValidatorTests.class
                .getResourceAsStream("/evaluation/structured-output-cases.json")) {
            return JsonMapper.shared().readValue(data, new TypeReference<List<EvaluationCase>>() {}).stream();
        }
    }

    record EvaluationCase(String name, StructuredOutputType outputType, String raw, String question,
                          FinancialContext contextId, Expected expected, String code) {
        @Override
        public String toString() {
            return name;
        }
    }

    record Expected(Status conversion, Status structural, Status beanValidation, Status semantic) {
    }
}
