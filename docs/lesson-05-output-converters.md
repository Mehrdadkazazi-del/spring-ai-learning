# Lesson 05 · Output converters

`StructuredOutputConverter<T>` combines Spring Core's `Converter<String,T>` and the format instructions interface `FormatProvider`. The model generates the text. A converter maps that text to Java after the model returns. [Converter sources in Spring AI 2.1.0](https://github.com/spring-projects/spring-ai/tree/v2.1.0/spring-ai-model/src/main/java/org/springframework/ai/converter)

| Converter | Actual 2.1.0 conversion | Model instructions |
| --- | --- | --- |
| `BeanOutputConverter<T>` | Runs whitespace, thinking-tag and Markdown block cleaners, then uses a Jackson 3 `JsonMapper`. The mapper creates a Jackson JavaType from the stored Type and deserializes to it. | A JSON-only instruction with the generated schema. |
| `MapOutputConverter` | Strips an exact enclosing lowercase JSON Markdown fence if present. Uses `JacksonJsonMessageConverter` to read UTF-8 bytes as a `HashMap`, configured to allow trailing tokens. | An object matching `java.util.HashMap` and JSON-only instructions, with no schema document. |
| `ListOutputConverter` | Delegates to `DefaultConversionService.convert(text, List.class)`. It splits on commas and trims items. A JSON array passed here leaves brackets and quotes in the resulting strings. | Comma-separated text with an inline example. |

The default bean mapper ignores unknown keys. It accepts a missing reference-valued record component as null and coerces certain scalar values, such as a number to a String. Unknown enum names and incompatible object/array shapes fail in the tested cases. Java records are populated through their constructors. The nested `Example` POJO demonstrates setter population inside a record. Markdown fence handling is built into these converters. The application adds no repair loop.

A map makes sense during exploration when the attribute names are open-ended. Code must inspect keys and runtime value types. A record gives callers named accessors, known field types, and a place for constraints. `ListOutputConverter` is useful for simple names without embedded commas. `BeanOutputConverter` with a generic target is the JSON array example.

Type erasure means `List.class` provides Jackson only the raw collection type. `new ParameterizedTypeReference<List<ConceptExplanation>>() {}` captures the element type in the anonymous subclass's generic signature. Spring AI passes `typeRef.getType()` through schema generation and Jackson's `constructType`. Our tests exercise the real generic converter and verify the element equals a `ConceptExplanation` record.

Spring MVC and the Spring AI converters use Jackson 3 classes under `tools.jackson`. The OpenAI Java SDK also brings its own Jackson 2 dependencies for provider transport. The application handles records and schema documents using Jackson 3.
