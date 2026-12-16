# Lesson 04 · Message composition

`PromptComposer` loads server-owned resources when its bean is created. For an assistant prompt it selects a `SystemPromptTemplate` by `PromptVersion` and calls `createMessage()`. For classification it renders the existing classification template and chooses a prefix of the example list using `PromptStrategy`.

```mermaid
flowchart TD
    A["PromptEngineeringController"] --> B["Validate message and enum selections"]
    B --> C["PromptComposer"]
    V["Version or classification resource"] --> C
    F["Optional server fixture as JSON data"] --> C
    E["Optional example user and assistant pairs"] --> C
    C --> P["Prompt with system, optional context, example pairs, final user question"]
    P --> T["PromptBudget.estimate"]
    T --> L["Preview or budget response"]
    T --> G["Validate budget and find inference service"]
    G --> D["ChatModel.call with explicit Prompt"]
    G --> H["fiatChatClient fluent classifier"]
    D --> R["ChatResponses.measure"]
    H --> R
    R --> X["Metadata and applicable deterministic checks"]
```

The system message sets the role and rules. The fixture is a separate user-role message containing an object with `fixtureId` and `data`. `PromptTemplate.createMessage(Map)` renders `grounded-answer.st` using one `record` value. The default `StTemplateRenderer` recognizes braces in the template. Rendering supplies encoded data once. The renderer does not recursively render the inserted value. The final question is constructed directly as a `UserMessage` and its text is preserved.

Message order matters because examples and prior context condition how the final request is interpreted. Conflicting system messages can make the intended instruction hierarchy ambiguous. Direct `ChatModel.call(Prompt)` sends the composed instruction list and leaves out the Fiat ChatClient default. The classification path uses `fiatChatClient.prompt().system(...).messages(...)` to replace the fluent system default and supplies the remaining messages in order. With this client's existing configuration, `fiatChatClient.prompt(explicitPrompt)` can retain the default and add the explicit messages. The Lesson 03 test `explicitPromptAddsASystemMessageWhereFluentSystemOverridesTheDefault` shows this difference.

In Spring AI 2.1.0, `OpenAiChatModel.buildRequestPrompt` uses model defaults if an explicit prompt has no options. When a direct prompt supplies options, the provided options are used. `DefaultChatClientUtils.toChatClientRequest` merges fluent options from the model's builder. Lesson 04 copies model settings and applies the output reservation, and the HTTP integration test checks the final options and message order. [Spring AI ChatClient](https://docs.spring.io/spring-ai/reference/api/chatclient.html)
