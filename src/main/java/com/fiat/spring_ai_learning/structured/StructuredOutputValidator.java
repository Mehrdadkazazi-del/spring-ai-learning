package com.fiat.spring_ai_learning.structured;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Stage;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Status;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Validation;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Violation;
import com.fiat.spring_ai_learning.structured.model.FinancialIntent;
import com.fiat.spring_ai_learning.structured.model.GroundedFinancialAnswer;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import jakarta.validation.Validator;
import org.springframework.ai.converter.CompositeResponseTextCleaner;
import org.springframework.ai.converter.MarkdownCodeBlockCleaner;
import org.springframework.ai.converter.ThinkingTagCleaner;
import org.springframework.ai.converter.WhitespaceCleaner;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

public final class StructuredOutputValidator {

    private static final String JSON_FENCE = "```json";
    private static final String FENCE_END = "```";
    private final JsonMapper json = JsonMapper.builder().enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).build();
    private final CompositeResponseTextCleaner beanCleaner = new CompositeResponseTextCleaner(
            new WhitespaceCleaner(), new ThinkingTagCleaner(), new MarkdownCodeBlockCleaner(), new WhitespaceCleaner());
    private final Map<StructuredOutputType, Schema> schemas = new EnumMap<>(StructuredOutputType.class);
    private final Validator beanValidator;

    public StructuredOutputValidator(Validator beanValidator) {
        this.beanValidator = beanValidator;
        var registry = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
        for (var type : StructuredOutputType.values()) {
            String schema = type.converter().getJsonSchema();
            if (!schema.isEmpty()) {
                schemas.put(type, registry.getSchema(json.readTree(schema)));
            }
        }
    }

    Validation validate(StructuredOutputType type, String raw, Stage conversion, Object value, String allowedSource) {
        Stage structural = validateStructure(type, raw, value);
        boolean mapped = conversion.status() == Status.PASS && value != null;
        Stage bean = mapped ? validateBeans(type, value) : Stage.skipped();
        Stage semantic = mapped ? validateSemantics(value, allowedSource) : Stage.skipped();
        boolean valid = mapped && structural.status() == Status.PASS
                && bean.status() != Status.FAIL && semantic.status() != Status.FAIL;
        return new Validation(type, conversion, structural, bean, semantic, valid);
    }

    private Stage validateStructure(StructuredOutputType type, String raw, Object value) {
        if (type == StructuredOutputType.LIST) {
            if (!(value instanceof List<?> list) || list.isEmpty() || list.contains("")) {
                return Stage.failed("NONEMPTY_LIST_ITEMS_REQUIRED");
            }
            return Stage.checked(List.of());
        }
        try {
            var node = json.readTree(type == StructuredOutputType.MAP ? cleanMap(raw) : beanCleaner.clean(raw));
            if (type == StructuredOutputType.MAP) {
                return node.isObject() ? Stage.checked(List.of()) : Stage.failed("JSON_OBJECT_REQUIRED");
            }
            // Only report known schema keywords. Validator messages can include model-controlled values and keys.
            List<Violation> violations = schemas.get(type).validate(node).stream()
                    .map(error -> new Violation("$", switch (error.getKeyword()) {
                        case "required" -> "MISSING_PROPERTY";
                        case "additionalProperties" -> "UNKNOWN_PROPERTY";
                        case "enum" -> "SCHEMA_ENUM_MISMATCH";
                        case "type" -> "SCHEMA_TYPE_MISMATCH";
                        default -> "SCHEMA_MISMATCH";
                    }))
                    .distinct().sorted(Comparator.comparing(Violation::code)).toList();
            return Stage.checked(violations);
        } catch (JacksonException ex) {
            return Stage.failed("MALFORMED_JSON");
        }
    }

    private static String cleanMap(String raw) {
        // MapOutputConverter recognizes this exact fence at the string boundaries.
        return raw.startsWith(JSON_FENCE) && raw.endsWith(FENCE_END)
                ? raw.substring(JSON_FENCE.length(), raw.length() - FENCE_END.length()) : raw;
    }

    private Stage validateBeans(StructuredOutputType type, Object value) {
        if (type == StructuredOutputType.MAP || type == StructuredOutputType.LIST) {
            return Stage.skipped();
        }
        List<Violation> violations = new ArrayList<>();
        if (type == StructuredOutputType.GENERIC) {
            var list = (List<?>) value;
            for (int i = 0; i < list.size(); i++) {
                addBeanViolations(violations, list.get(i), "$[" + i + "]");
            }
        } else {
            addBeanViolations(violations, value, "$");
        }
        return Stage.checked(violations.stream()
                .sorted(Comparator.comparing(Violation::path).thenComparing(Violation::code)).toList());
    }

    private void addBeanViolations(List<Violation> violations, Object bean, String prefix) {
        if (bean == null) {
            violations.add(new Violation(prefix, "NOT_NULL"));
            return;
        }
        beanValidator.validate(bean).forEach(violation -> {
            String code = switch (violation.getConstraintDescriptor().getAnnotation().annotationType().getSimpleName()) {
                case "NotBlank" -> "NOT_BLANK";
                case "NotNull" -> "NOT_NULL";
                case "Size" -> "SIZE";
                default -> "BEAN_CONSTRAINT";
            };
            violations.add(new Violation(prefix + "." + violation.getPropertyPath(), code));
        });
    }

    private static Stage validateSemantics(Object value, String allowedSource) {
        List<Violation> violations = new ArrayList<>();
        if (value instanceof FinancialIntent intent) {
            if (Boolean.TRUE.equals(intent.clarificationRequired())
                    && !StringUtils.hasText(intent.clarificationQuestion())) {
                violations.add(new Violation("$.clarificationQuestion", "CLARIFICATION_REQUIRED"));
            }
            if (Boolean.FALSE.equals(intent.clarificationRequired()) && intent.clarificationQuestion() != null) {
                violations.add(new Violation("$.clarificationQuestion", "UNEXPECTED_CLARIFICATION"));
            }
        } else if (value instanceof GroundedFinancialAnswer answer) {
            validateGrounding(answer, allowedSource, violations);
        } else {
            return Stage.skipped();
        }
        return Stage.checked(violations);
    }

    private static void validateGrounding(GroundedFinancialAnswer answer, String allowedSource,
                                          List<Violation> violations) {
        var ids = answer.sourceIds();
        if (ids != null && ids.stream().anyMatch(id -> allowedSource == null || !allowedSource.equals(id))) {
            violations.add(new Violation("$.sourceIds", "UNAUTHORIZED_SOURCE"));
        }
        var missing = answer.missingInformation();
        switch (answer.status()) {
            case ANSWERED -> {
                if (!StringUtils.hasText(answer.answer())) {
                    violations.add(new Violation("$.answer", "ANSWER_REQUIRED"));
                }
                if (allowedSource == null || ids == null || !ids.contains(allowedSource)) {
                    violations.add(new Violation("$.sourceIds", "ALLOWED_SOURCE_REQUIRED"));
                }
                if (missing != null && !missing.isEmpty()) {
                    violations.add(new Violation("$.missingInformation", "UNEXPECTED_MISSING_INFORMATION"));
                }
            }
            case INSUFFICIENT_INFORMATION -> {
                if (!"".equals(answer.answer())) {
                    violations.add(new Violation("$.answer", "ANSWER_MUST_BE_EMPTY"));
                }
                if (ids != null && !ids.isEmpty()) {
                    violations.add(new Violation("$.sourceIds", "SOURCES_MUST_BE_EMPTY"));
                }
                if (missing == null || missing.isEmpty()) {
                    violations.add(new Violation("$.missingInformation", "MISSING_INFORMATION_REQUIRED"));
                }
            }
            case null -> { } // Bean Validation reports the missing status.
        }
    }
}
