# Lesson 03 · Runtime options

`ChatOptions extends ModelOptions` defines portable fields such as the model, temperature, top-p and `maxTokens`. `OpenAiChatOptions` implements Spring AI's provider-facing chat option interfaces, which extend `ChatOptions`. Its builder additionally exposes `maxCompletionTokens`. This lab maps the HTTP field `maxTokens` to that provider-specific method. The OpenAI Chat Completions adapter serializes it as `max_completion_tokens`. Portable `ChatOptions.Builder.maxTokens` corresponds to the older `max_tokens` field with this adapter. The test-only client exercises the portable builder. [OpenAiChatOptions Javadoc](https://docs.spring.io/spring-ai/docs/2.1.x/api/org/springframework/ai/openai/OpenAiChatOptions.html)

The framework binds startup options through `OpenAiChatProperties`, whose `toOptions()` builds options for `OpenAiChatModel`. The app's existing `LLM_MODEL` binding selects the startup model. The fixture additionally sets `spring.ai.openai.chat.temperature`, `spring.ai.openai.chat.top-p` and `spring.ai.openai.chat.max-completion-tokens` to distinguish actual defaults from omissions. The production client has no separate `defaultOptions` customizer.

```mermaid
flowchart TD
    Start[OpenAiChatModel startup options]
    Start --> Empty[Direct Prompt without options uses startup options]
    Supplied[Direct Prompt with options] --> Exact[Use supplied provider options as a whole]
    Start --> Clone[Fluent starts with model options mutate]
    Client[Client default customizer copy] --> Choice[Resolve request customizer]
    Explicit[Prompt options combine with copied client customizer] --> Choice
    Fluent[Fluent options replaces the client customizer] --> Choice
    Choice --> Clone
    Clone --> Build[Build effective provider options before advisors]
    Build --> Json[Model createRequest serializes SDK fields]
    Exact --> Json
    Empty --> Json
```

For direct `OpenAiChatModel.call(Prompt)`, `buildRequestPrompt` supplies startup options only when `Prompt.getOptions()` is null. A non-null options object takes the whole slot. If a direct experiment needs an override while keeping defaults, copy the provider options through `((OpenAiChatOptions) chatModel.getOptions()).mutate()`, set the desired field and build. The provider adapter expects its own options type on this path.

For the fluent path, `DefaultChatClientUtils.toChatClientRequest` starts with `getOptions().mutate()` and combines the selected customizer over it before the advisor chain. In 2.1.0, fluent `.options(builder)` replaces a copied **client** customizer, while `prompt(Prompt)` combines the prompt options into that copied customizer. Both then apply the result over **model** defaults. The application supplies fresh, per-call builders and avoids mutating shared defaults. The options endpoint accepts no model selection. [Model defaults and direct calls](https://docs.spring.io/spring-ai/reference/2.1-SNAPSHOT/models/chat.html) · [ChatClient defaults](https://docs.spring.io/spring-ai/reference/2.1-SNAPSHOT/chatclient/defaults.html)

| Input | Meaning and limit |
| --- | --- |
| `temperature` | Sampling scale. Finite, 0 to 2 inclusive. Lower values often reduce variation. Temperature zero does not universally guarantee deterministic output. |
| `topP` | Nucleus sampling cutoff for cumulative probability mass. Finite, greater than 0 and at most 1. |
| `maxTokens` | Requested output token limit, from 1 to 2,048 inclusive. This is separate from the model's context window and the input text field's UTF-16 length limit. A context window constrains the tokens available for the interaction, with details defined by the provider and model. |

Omitted runtime fields preserve model defaults in this lab. An explicit temperature of zero is serialized as zero. A provider may reject or ignore a sampling option, may limit the allowed range or may only accept a specific token-cap field. The app forwards the selected fields without a compatibility fallback. The existing SDK retry policy still applies to eligible failures. GapGPT behavior for these options remains unverified. Comparing captured JSON proves how the application configured a request, without predicting its answer.

Read `ChatClientPromptTests.explicitPromptCombinesWithClientDefaultsButFluentOptionsReplaceTheClientCustomizer` first. Then debug `PromptLabEndpointsTests.directRuntimeOptionsReplaceDefaultsUnlessCopiedFromTheModel` and `runtimeOptionsPreserveModelAndOmittedDefaultsWithoutLeaking`.
