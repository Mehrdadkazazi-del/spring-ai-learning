# Lesson 05 · Prompt-based, JSON object and native schema modes

| Mode | Prompt content | OpenAI Chat Completions request |
| --- | --- | --- |
| `PROMPT` | Task instructions, user question and converter formatting instructions. | No `response_format` override. |
| `JSON_OBJECT` | Task instructions explicitly asking for a JSON object and naming expected fields. | `"response_format":{"type":"json_object"}`. |
| `JSON_SCHEMA` | Task instructions and user question. The converter's textual template is omitted by the framework. | `"response_format":{"type":"json_schema","json_schema":{"name":"json_schema","strict":true,"schema":{...}}}`. |

JSON object mode asks the provider for valid JSON. The app supplies field hints because the provider receives no field schema in that mode. With JSON Schema mode, a supporting provider constrains completed output to a supported schema subset. For OpenAI, use a root object and require its properties, with `additionalProperties: false` on objects. Nullable fields can use a union that includes null. Check provider and model support, the permitted schema keywords and the limits on size and nesting. A top-level `List<T>` schema is a prompt-based example in this project. Provider refusals, token limits, and application semantics still need handling. [OpenAI Structured Outputs guide](https://developers.openai.com/api/docs/guides/structured-outputs)

## How Spring AI 2.1.0 sends each mode

- JSON object mode builds `OpenAiChatModel.ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build()` and applies it with `OpenAiChatOptions.Builder.responseFormat(...)`. The lesson copies the configured model defaults first.
- Native schema mode calls `responseEntity(ConceptExplanation.class, ChatClient.EntityParamSpec::useProviderStructuredOutput)`. The call spec marks its context for native output. `ChatModelCallAdvisor.augmentWithFormatInstructions` sees `StructuredOutputChatOptions` and sets `outputSchema(...)` on its builder. It returns before appending the format instructions. The framework would append them if the options lacked native support. The lesson supplies `OpenAiChatOptions` explicitly and uses the existing OpenAI-only service configuration.
- `OpenAiChatOptions.Builder.outputSchema` selects `JSON_SCHEMA`. `OpenAiChatModel.createRequest` calls `applyResponseFormat`, and `jsonSchemaResponseFormat` converts the schema into the SDK object, names it `json_schema` and uses `strict: true` when strictness is unspecified. The existing OpenAI Java SDK serializes these options. [OpenAiChatOptions source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/models/spring-ai-openai/src/main/java/org/springframework/ai/openai/OpenAiChatOptions.java) · [OpenAiChatModel source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/models/spring-ai-openai/src/main/java/org/springframework/ai/openai/OpenAiChatModel.java)

The fake provider confirms the outgoing HTTP path, exact response-format fields, schema strictness, and prompt content. A live provider would be needed to verify model or endpoint support, enforcement, refusal behavior, and response quality. GapGPT support for native schema enforcement is unverified. A native HTTP 400 or 422 surfaces as a sanitized `NATIVE_REQUEST_REJECTED` gateway error. Other upstream errors keep the existing mappings. The lesson makes zero fallback attempts.

`/compare` prepares both requests with the same task, question, target class, model and sampling options before the first invocation. Its two output controls are intentionally different. Inference runs in sequence. An unusable response stops the comparison and a provider rejection is visible as an HTTP error. Two results from one comparison are insufficient to establish relative accuracy, latency or cost.
