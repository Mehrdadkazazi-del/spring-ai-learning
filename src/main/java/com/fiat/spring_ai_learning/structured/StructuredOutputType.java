package com.fiat.spring_ai_learning.structured;

import java.util.List;
import java.util.Map;

import com.fiat.spring_ai_learning.structured.model.ConceptExplanation;
import com.fiat.spring_ai_learning.structured.model.FinancialIntent;
import com.fiat.spring_ai_learning.structured.model.GroundedFinancialAnswer;
import com.fiat.spring_ai_learning.structured.model.NestedExplanation;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.converter.ListOutputConverter;
import org.springframework.ai.converter.MapOutputConverter;
import org.springframework.ai.converter.StructuredOutputConverter;
import org.springframework.core.ParameterizedTypeReference;

public enum StructuredOutputType {
    CONCEPT(ConceptExplanation.class),
    NESTED(NestedExplanation.class),
    GENERIC(new ParameterizedTypeReference<List<ConceptExplanation>>() {}),
    INTENT(FinancialIntent.class),
    GROUNDED(GroundedFinancialAnswer.class),
    MAP(new ParameterizedTypeReference<Map<String, Object>>() {}, new MapOutputConverter()),
    LIST(new ParameterizedTypeReference<List<String>>() {}, new ListOutputConverter());

    private final String javaType;
    private final StructuredOutputConverter<?> converter;

    <T> StructuredOutputType(Class<T> type) {
        this(ParameterizedTypeReference.forType(type));
    }

    <T> StructuredOutputType(ParameterizedTypeReference<T> type) {
        this(type, new BeanOutputConverter<>(type));
    }

    <T> StructuredOutputType(ParameterizedTypeReference<T> type, StructuredOutputConverter<T> converter) {
        this.javaType = type.getType().getTypeName();
        this.converter = converter;
    }

    public String javaType() {
        return javaType;
    }

    public StructuredOutputConverter<?> converter() {
        return converter;
    }
}
