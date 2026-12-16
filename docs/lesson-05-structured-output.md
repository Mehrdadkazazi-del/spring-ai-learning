# Lesson 05 · Structured output

Lesson 04 returns natural-language answers and checks selected properties of the text. When application code needs an intent enum, a list of typed records, or source identifiers, prose creates an ambiguous integration contract. This lesson turns the model response into a Java value and checks that value before returning it.

## Try it locally

Use **Spring AI Learning - Local** or start the application with the `dev` profile. The Postman folder **Lesson 05 — Structured Output** labels each example by whether it contacts the provider. The examples below use the existing base URL.

```bash
curl -sS http://localhost:8090/api/v1/ai/structured/schema \
  -H 'Content-Type: application/json' -d '{"outputType":"CONCEPT"}'
curl -sS http://localhost:8090/api/v1/ai/structured/validate \
  -H 'Content-Type: application/json' -d '{"outputType":"CONCEPT","raw":"{}"}'
```

The second example converts successfully into a record containing nulls. The structural stage reports missing properties and Jakarta Bean Validation reports object constraints.

## Endpoint contracts

All routes use POST with a JSON body and share `/api/v1/ai/structured`. Identifiers are case-sensitive. Recognized output types are `CONCEPT`, `NESTED`, `GENERIC`, `INTENT`, `GROUNDED`, `MAP`, and `LIST`. The app chooses all Java types on the server.

| Route | Request fields | Result |
| --- | --- | --- |
| `/schema` | `outputType` for a bean target | `outputType`, `javaType`, JSON object `schema`. Map and list return HTTP 400 for this operation. |
| `/format` | `outputType` | `outputType`, converter name, literal `format`, `hasSchema`. |
| `/convert` | `outputType`, string `raw` | Conversion stage plus the mapped `value`, which can be null. |
| `/validate` | `outputType`, string `raw`, optional `contextId` for `GROUNDED` | Conversion, structural, Bean Validation and semantic stages plus `valid`. |
| `/bean` | `message` | `ConceptExplanation` from explicit converter and direct `ChatModel`. |
| `/entity` | `message` | `ConceptExplanation` from `ChatClient.responseEntity`. |
| `/map` | `message` | Dynamic `Map<String,Object>` from a JSON object. |
| `/list` | `message` | `List<String>` from comma-delimited text. |
| `/generic` | `message` | `List<ConceptExplanation>` from a JSON array. |
| `/native` | `message`, optional `mode` | `ConceptExplanation` with `JSON_SCHEMA` (default) or `JSON_OBJECT`. |
| `/intent` | `message` in English or Persian | Validated `FinancialIntent`. |
| `/grounded` | `message`, optional `contextId` | Validated `GroundedFinancialAnswer`. |
| `/compare` | `message` | `modelInvocations: 2` and two inference envelopes, `prompt` and `nativeResult`. |

`contextId` accepts `NONE` (default), `WITHDRAWAL_POLICY` or `TRANSACTION_STATISTICS`. Inference responses wrap the typed `value` with `mode` and `metadata` containing model, token usage, finish reason and latency. Missing provider metadata can appear as null. Local diagnostics return HTTP 200 even when the supplied text fails conversion or validation. Bounds are 40 UTF-16 code units for identifiers, 4,000 for inference messages, and 16,000 for the synthetic `raw` field.

## Follow one request through the code

1. `StructuredOutputController` validates the request. The offline routes select a converter from `StructuredOutputType`. Inference resolves the conditionally available service through `ObjectProvider`.
2. `StructuredOutputService` chooses the target, task instructions and provider options. Use `/bean` to see the explicit `getFormat()` call and the literal append to the final user message. Use `/entity` to follow the equivalent work inside ChatClient.
3. The existing `ChatModel` uses the OpenAI Chat Completions integration. The app extracts text and metadata from the same response, then converts the text through the framework converter or reads the entity that ChatClient already converted.
4. `StructuredOutputValidator` checks the JSON structure, explicitly calls Jakarta Validator, and checks application semantics. MVC sends the accepted typed value. Errors use Problem Details and safe codes.

Continue with [JSON Schema](lesson-05-json-schema.md), [converters](lesson-05-output-converters.md), [ChatClient entity mapping](lesson-05-chat-client-entity.md), [native modes](lesson-05-native-structured-output.md), [validation](lesson-05-validation.md), and [financial examples](lesson-05-financial-intent.md). Use the [source-study guide](lesson-05-source-study.md) and [exercises](lesson-05-exercises.md) to trace these paths in IntelliJ.
