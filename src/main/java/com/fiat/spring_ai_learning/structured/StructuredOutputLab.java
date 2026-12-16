package com.fiat.spring_ai_learning.structured;

import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Conversion;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Format;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Schema;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Stage;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Validation;
import org.springframework.ai.converter.StructuredOutputConverter;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.messaging.converter.MessageConversionException;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.StreamReadException;
import tools.jackson.databind.ObjectMapper;

public final class StructuredOutputLab {

    public static final int MAX_RAW_LENGTH = 16_000;

    private final ObjectMapper json;
    private final StructuredOutputValidator validator;

    public StructuredOutputLab(ObjectMapper json, StructuredOutputValidator validator) {
        this.json = json;
        this.validator = validator;
    }

    public Schema schema(StructuredOutputType type) {
        String schema = type.converter().getJsonSchema();
        if (schema.isEmpty()) {
            throw StructuredOutputException.badRequest("SCHEMA_UNAVAILABLE", "Choose a bean output type for schema generation.");
        }
        return new Schema(type, type.javaType(), json.readTree(schema));
    }

    public Format format(StructuredOutputType type) {
        var converter = type.converter();
        return new Format(type, converter.getClass().getSimpleName(), converter.getFormat(),
                !converter.getJsonSchema().isEmpty());
    }

    public Conversion<?> convert(StructuredOutputType type, String raw) {
        return convert(type, type.converter(), raw);
    }

    public Validation validate(StructuredOutputType type, String raw, String allowedSource) {
        var conversion = convert(type, raw);
        return validator.validate(type, raw, conversion.conversion(), conversion.value(), allowedSource);
    }

    <T> Conversion<T> convert(StructuredOutputType type, StructuredOutputConverter<T> converter, String raw) {
        if (raw.isBlank()) {
            return new Conversion<>(type, Stage.failed("EMPTY_OUTPUT"), null);
        }
        try {
            return new Conversion<>(type, Stage.checked(java.util.List.of()), converter.convert(raw));
        } catch (JacksonException | MessageConversionException ex) {
            return new Conversion<>(type, Stage.failed(conversionCode(ex)), null);
        }
    }

    static String conversionCode(RuntimeException failure) {
        return NestedExceptionUtils.getMostSpecificCause(failure) instanceof StreamReadException
                || failure instanceof StreamReadException ? "MALFORMED_JSON" : "CONVERSION_FAILED";
    }
}
