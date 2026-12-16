package com.fiat.spring_ai_learning.structured;

import java.util.List;

import com.fiat.spring_ai_learning.structured.model.ConceptExplanation;
import com.fiat.spring_ai_learning.structured.model.ConceptExplanation.Difficulty;
import com.fiat.spring_ai_learning.structured.model.NestedExplanation;
import org.junit.jupiter.api.Test;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.converter.ListOutputConverter;
import org.springframework.ai.converter.MapOutputConverter;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.messaging.converter.MessageConversionException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StructuredOutputConverterTests {

    private static final String CONCEPT = """
            {"concept":"Prompt","summary":"An ordered model request","difficulty":"BEGINNER","keyPoints":["Roles"]}
            """.strip();
    private final BeanOutputConverter<ConceptExplanation> bean = new BeanOutputConverter<>(ConceptExplanation.class);

    @Test
    void beanUsesItsActualJacksonDefaultsAndFenceCleaner() {
        var plain = bean.convert(CONCEPT);
        assertThat(plain.difficulty()).isEqualTo(Difficulty.BEGINNER);
        assertThat(bean.convert("  ```json\n" + CONCEPT + "\n```\n")).isEqualTo(plain);
        assertThat(bean.convert(CONCEPT.replace("\"concept\":", "\"extra\":true,\"concept\":"))).isEqualTo(plain);
        assertThat(bean.convert("{}").concept()).isNull();
        assertThat(bean.convert("null")).isNull();
        assertThat(bean.convert(CONCEPT.replace("\"Prompt\"", "37")).concept()).isEqualTo("37");
        assertThatThrownBy(() -> bean.convert("{unclosed")).isInstanceOf(JacksonException.class);
        assertThatThrownBy(() -> bean.convert(CONCEPT.replace("BEGINNER", "made-up"))).isInstanceOf(JacksonException.class);
        assertThatThrownBy(() -> bean.convert(CONCEPT.replace("[\"Roles\"]", "{}"))).isInstanceOf(JacksonException.class);
    }

    @Test
    void nestedPojoAndGenericElementsKeepTheirTypes() {
        var nested = new BeanOutputConverter<>(NestedExplanation.class)
                .convert("{\"explanation\":" + CONCEPT + ",\"example\":{\"input\":\"Question\",\"output\":\"Answer\"}}");
        assertThat(nested.example().getInput()).isEqualTo("Question");
        assertThat(nested.example().getOutput()).isEqualTo("Answer");
        var generic = new BeanOutputConverter<>(new ParameterizedTypeReference<List<ConceptExplanation>>() {});
        assertThat(generic.convert("[" + CONCEPT + "]")).singleElement().isEqualTo(bean.convert(CONCEPT));
    }

    @Test
    void mapParsesJsonObjectsAndSupportsExactFence() {
        var map = new MapOutputConverter();
        assertThat(map.getJsonSchema()).isEmpty();
        assertThat(map.getFormat()).contains("java.util.HashMap");
        assertThat(map.convert("```json\n{\"name\":\"ChatClient\",\"methods\":3}\n```"))
                .containsEntry("name", "ChatClient").containsEntry("methods", 3);
        assertThat(map.convert("{\"name\":\"ChatClient\"} {}")).containsEntry("name", "ChatClient");
        assertThatThrownBy(() -> map.convert("[1,2]")).isInstanceOf(MessageConversionException.class);
    }

    @Test
    void listUsesCommaDelimitersAndRetainsJsonPunctuation() {
        var list = new ListOutputConverter();
        assertThat(list.getJsonSchema()).isEmpty();
        assertThat(list.getFormat()).contains("comma-separated");
        assertThat(list.convert("ChatModel, Prompt, ChatClient")).containsExactly("ChatModel", "Prompt", "ChatClient");
        assertThat(list.convert("[\"ChatModel\",\"Prompt\"]")).containsExactly("[\"ChatModel\"", "\"Prompt\"]");
    }

    @Test
    void generatedSchemaHasTypesButOmitsBeanValidationConstraints() {
        var json = JsonMapper.shared();
        var schema = json.readTree(bean.getJsonSchema());
        assertThat(schema.path("$schema").asString()).contains("2020-12");
        assertThat(schema.path("additionalProperties").asBoolean()).isFalse();
        assertThat(schema.path("required").toString()).contains("concept", "summary", "difficulty", "keyPoints");
        assertThat(schema.path("properties").path("concept").has("minLength")).isFalse();
        assertThat(schema.path("properties").path("keyPoints").has("minItems")).isFalse();
        assertThat(schema.path("properties").path("difficulty").path("enum").toString()).contains("BEGINNER", "ADVANCED");
        var nested = json.readTree(StructuredOutputType.NESTED.converter().getJsonSchema());
        assertThat(nested.path("properties").path("example").toString()).contains("input", "output", "additionalProperties");
        var generic = json.readTree(StructuredOutputType.GENERIC.converter().getJsonSchema());
        assertThat(generic.path("type").asString()).isEqualTo("array");
        assertThat(generic.path("items").toString()).contains("difficulty");
    }
}
