# Lesson 05 · IntelliJ source study

Reload the Maven project and attach the resolved 2.1.0 source JARs in IntelliJ. Open **External Libraries** and locate `spring-ai-model`, `spring-ai-commons`, `spring-ai-client-chat` and `spring-ai-openai`. The breakpoint names below come from the resolved sources.

## Offline path

1. Debug **Spring AI Learning - Local**. Set a breakpoint at `StructuredOutputController.schema`. Send the local **Record schema** Postman request. Inspect the allowlisted type and then the JSON object returned by `StructuredOutputLab.schema`.
2. To observe converter construction at startup, set breakpoints in the private `BeanOutputConverter(Type, JsonMapper, ResponseTextCleaner)` constructor, `BeanOutputConverter.generateSchema` and `JsonSchemaGenerator.generateForType` before restarting. The allowlist keeps converter instances for the offline lab.
3. Send local **CONCEPT format instructions**. Step into `BeanOutputConverter.getFormat` to see the schema embedded in its text template. Compare with `MapOutputConverter.getFormat` and `ListOutputConverter.getFormat`.
4. Send **Markdown-fenced record conversion**. Stop in `StructuredOutputLab.convert` and `BeanOutputConverter.convert` just before `jsonMapper.readValue`. Inspect the cleaned string and target Java type. Try the nested target or the parameterized list to observe nested and generic types.
5. Send **Semantic validation failure**. Break in `StructuredOutputValidator.validateStructure`, `addBeanViolations`, and `validateSemantics`. Trace the report back through `StructuredOutputController.validate`. Use a blank summary to make Bean Validation fail while the schema check passes.

## Fake-provider inference path

Debug `StructuredOutputEndpointsTests` to get actual provider request DTOs and synthetic responses without credentials or network calls.

| Breakpoint | What to inspect |
| --- | --- |
| `StructuredOutputService.bean`, `promptBased`, `invoke` | Explicit converter construction, message roles, literal format instructions and the single `model.call`. |
| `StructuredOutputService.grounded` and `PromptComposer.compose` | The trusted fixture ID and the JSON context message. |
| `DefaultChatClient.DefaultCallResponseSpec.responseEntity` and `doResponseEntity` | The selected converter, output context attributes, assistant text conversion and Spring AI response wrapper. |
| `DefaultChatClient.DefaultCallResponseSpec.resolveAdvisorChain` and `ChatModelCallAdvisor.augmentWithFormatInstructions` | Native context flag, mutated options or appended instructions. |
| `OpenAiChatModel.createRequest(Prompt, boolean)`, `applyResponseFormat`, `jsonSchemaResponseFormat` | Effective OpenAI SDK request options, schema, strictness and message list. |
| `ChatEndpointsTests.ProviderStub.intercept` after `request.body().writeTo(body)` | Serialized request JSON. Debug the comparison test to inspect the two bodies. |
| `BeanOutputConverter.convert`, `StructuredOutputValidator.validateBeans`, `validateGrounding` | Jackson conversion, cascaded Jakarta validation and source-authorization rules. |
| `StructuredOutputException.invalidOutput`, `GlobalExceptionHandler.requestRejected` or `providerFailure` | Safe Problem Detail fields leaving the application. |
| `StructuredOutputService.validated` | Typed result and metadata derived from the same model response. |

Start with `StructuredOutputController` and `StructuredResults`, then study the model records and `StructuredOutputType`. Follow `StructuredOutputLab` into the framework converter, then `StructuredOutputValidator`. Read `StructuredOutputService` alongside the capture tests and conclude with the two financial prompts.
