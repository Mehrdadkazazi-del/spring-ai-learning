# Lesson 03 · Exercises

Use the Local configuration for preview and invalid requests. Use the fake-provider tests for inference and debugger exercises without spending provider credits.

1. Debug the direct and fluent equivalent requests. Write down which objects exist immediately before the model invocation in each path.
2. Place a breakpoint on the direct `Prompt` constructor. Inspect its instructions and option fields before stepping into the model.
3. Inspect the captured JSON message array. Trace its order back to the message objects in memory.
4. Compare a role-based request using `.system(...)` with a `Prompt` containing a `SystemMessage`. Record the system entries that reach the model.
5. Call `PromptTemplate.render(Map)` in a unit test with a classpath resource and inspect the resulting text without creating a `ChatClient`.
6. Use a JSON block first as part of the template and then as a parameter. Repeat with custom delimiters and the no-op renderer.
7. Compare portable `ChatOptions` and `OpenAiChatOptions` in the debugger. Identify the effect of an omitted setting and of an explicit zero.
8. Send a request with all the runtime options and follow it with a request with none. Explain the differences between the SDK JSON bodies.
9. Construct a zero-shot prompt using only the few-shot system instruction and the final user message. Compare the two instruction lists in the debugger.
10. Stop immediately after the model returns. Find the first `Generation`, its `AssistantMessage`, and the usage, model and finish reason fields. Repeat with the missing-usage test.

## IntelliJ source study guide

Reload Maven, download sources for Spring AI 2.1.0 and set the following breakpoints. Debug `PromptLabEndpointsTests.runtimeOptionsPreserveModelAndOmittedDefaultsWithoutLeaking` end to end using MockMvc. The OkHttp interceptor captures the real provider JSON and supplies the HTTP response inside the test process. Use `directAndFluentEndpointsSendTheSameDefaultSystemAndUserMessages` for both model paths and `templateAndFewShotRequestsReachTheProviderWithExpectedMessages` for the template path.

| Class | Method and line to inspect |
| --- | --- |
| `org.springframework.ai.chat.prompt.Prompt` | `Prompt(List<Message>, ChatOptions)`, where the message list and options are stored. |
| `org.springframework.ai.chat.prompt.PromptTemplate` | `createMessage(Map)`, then `render(Map)` at renderer delegation. |
| `org.springframework.ai.chat.prompt.SystemPromptTemplate` | `createMessage(Map)`, where rendering feeds a `SystemMessage`. |
| `org.springframework.ai.template.st.StTemplateRenderer` | `apply`, at StringTemplate construction and validation. |
| `org.springframework.ai.chat.client.DefaultChatClient` | `prompt(Prompt)`, where explicit messages and options are added. |
| `org.springframework.ai.chat.client.DefaultChatClient$DefaultChatClientRequestSpec` | `call()`, where the response spec and advisor chain are prepared. |
| `org.springframework.ai.chat.client.DefaultChatClientUtils` | `toChatClientRequest`, at `getOptions().mutate()`, `combineWith(...)` and the processed prompt. |
| `org.springframework.ai.chat.client.DefaultChatClient$DefaultCallResponseSpec` | `doGetObservableChatClientResponse`, at `advisorChain.nextCall(...)`. |
| `org.springframework.ai.chat.client.advisor.ChatModelCallAdvisor` | `adviseCall`, at `chatModel.call(...)`. |
| `com.fiat.spring_ai_learning.service.PromptLabService` | `chatUsingModel`, at the direct `chatModel.call(prompt)`. |
| `org.springframework.ai.openai.OpenAiChatModel` | `call` and `buildRequestPrompt` for direct option selection. |
| `org.springframework.ai.openai.OpenAiChatModel` | `createRequest` and `applyOutputOptions` for SDK request construction. |
| `org.springframework.ai.openai.http.okhttp.SpringAiOpenAiHttpClient` | `execute`, where OkHttp executes the request or invokes the test interceptor. |
| `org.springframework.ai.openai.OpenAiChatModel` | `toChatResponse`, where provider choices and metadata are adapted. |
| `com.fiat.spring_ai_learning.service.ChatResponses` | `measure`, after `call.get()`, and `tokenUsage`, at the `EmptyUsage` check. |

Inspect test fixtures instead of copying debugger captures that contain actual keys or provider data.

## Technical interview questions

1. What generic types does `ChatModel` pass to `Model`?
2. How is `StreamingChatModel` related to `ChatModel`?
3. Where does Dependency Inversion appear in the direct call?
4. Which layer translates a `Prompt` into provider-specific JSON?
5. How are `Message`, `Content` and `AbstractMessage` related?
6. How does an assistant example differ from an assistant generation?
7. What is the conceptual purpose of a `ToolResponseMessage`?
8. What is the difference between a `Prompt` and a `PromptTemplate`?
9. How do `PromptTemplate` and `SystemPromptTemplate` choose a message type?
10. What is the default renderer's behavior on missing variables?
11. How can delimiter choices change which characters are interpreted as template syntax?
12. How does parameter substitution differ from preventing prompt injection?
13. How do the three `ChatClient.prompt` overloads handle explicit messages?
14. When does a fluent call reach the provider?
15. How does direct option replacement differ from ChatClient customization?
16. Which defaults survive when fluent options replace a client customizer?
17. Why does the request use a fresh options builder rather than sharing a mutable builder?
18. How are an output token limit, context window and request character limit different?
19. How are absent metadata and zero measured tokens represented?
20. Why should a provider failure be tested with both HTTP status and a sanitized response body?
