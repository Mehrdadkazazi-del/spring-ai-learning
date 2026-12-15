# Lesson 02 request lifecycle

Postman sends JSON to Spring MVC. MVC deserializes a `ChatRequest`, then `ChatController` validates the message and invokes the chosen `AiService` method.

```mermaid
sequenceDiagram
    participant P as Postman
    participant C as ChatController
    participant S as AiService
    participant Client as DefaultChatClient
    participant Advisor as ChatModelCallAdvisor
    participant Model as OpenAiChatModel
    participant SDK as OpenAI Java SDK and OkHttp
    participant LLM as LLM Provider
    P->>C: POST JSON message
    C->>S: Valid message
    S->>Client: prompt().user(message).call()
    Note over Client: Construct the request and advisor chain
    S->>Client: content() or chatResponse()
    Client->>Advisor: Execute the observed call chain
    Advisor->>Model: call(Prompt)
    Model->>SDK: Create Chat Completion
    SDK->>LLM: POST to the API prefix plus /chat/completions
    LLM-->>SDK: Provider HTTP response
    SDK-->>Model: Parsed ChatCompletion
    Model-->>S: ChatResponse or selected answer via ChatClient
    S-->>C: DTO data
    C-->>P: JSON or sanitized Problem Details
```

In Spring AI 2.1.0, `DefaultChatClient.prompt()` creates a request specification using the client defaults. `DefaultChatClient.DefaultChatClientRequestSpec.user(String)` supplies the current user text. `call()` creates the advisor chain and prepares a response specification. `DefaultChatClientUtils.toChatClientRequest` places the default system message first and the incoming user message last. `call()` itself prepares the invocation. The terminal `content()` or `chatResponse()` method executes it.

`DefaultCallResponseSpec.doGetObservableChatClientResponse` runs the call advisor chain. The built-in `ChatModelCallAdvisor.adviseCall` delegates to `ChatModel.call`. This application supplies no custom advisors. `OpenAiChatModel.internalCall` invokes the SDK's synchronous raw-response Chat Completions call, parses the completion and maps choices to `Generation` objects. It supplies response model and usage metadata, including an `EmptyUsage` sentinel when provider usage is absent. Spring AI converts standard finish reasons to enum names such as `STOP` and preserves unknown reasons as sent. [Spring AI 2.1.0 ChatClient source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-client-chat/src/main/java/org/springframework/ai/chat/client/DefaultChatClient.java) · [Spring AI 2.1.0 OpenAI model source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/models/spring-ai-openai/src/main/java/org/springframework/ai/openai/OpenAiChatModel.java)

```mermaid
sequenceDiagram
    participant S as AiService
    participant R as DefaultCallResponseSpec
    alt Basic chat
        S->>R: content()
        R-->>S: First generation text or null
    else Metadata chat
        S->>R: chatResponse()
        R-->>S: ChatResponse or null
        Note over S: Read first generation, response metadata, and real usage
    end
```

Both terminal methods execute the advisor chain independently. Call one per request. `AiService.chatWithMetadata` reads the text and finish reason from the first generation, model and usage from response metadata, and measures the invocation with `System.nanoTime()`. It emits null for missing or blank text, missing finish reason or model, and absent token usage. A provider-reported zero remains zero.

## Debugging in IntelliJ

1. Reload Maven and download sources from the Maven tool window or the library source prompt. Confirm that IntelliJ attaches the `2.1.0-sources.jar` for Spring AI.
2. Set application breakpoints in `AiConfig.fiatChatClient`, `ChatController.chatWithMetadata` and `AiService.chatWithMetadata` at the `chatResponse()` call.
3. Use **Navigate → Class** and set library breakpoints on the executable lines below. The class and method names refer to the installed 2.1.0 sources.
4. Debug **Spring AI Learning - OpenAI** and send the metadata request from Postman to follow a live request. To debug without provider credentials or a billable request, debug `ChatEndpointsTests.metadataUsesTheProviderValuesFromOneResponse` instead. Its interceptor supplies the HTTP response inside the test process.

| Fully qualified class | Breakpoint |
| --- | --- |
| `org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration` | `openAiChatModel`, at `resolveCommonProperties(...)`. |
| `org.springframework.ai.model.chat.client.autoconfigure.ChatClientAutoConfiguration` | `chatClientBuilder`, at `ChatClient.builder(...)`. |
| `org.springframework.ai.chat.client.DefaultChatClient` | `prompt()`, at the invocation with an empty `Prompt`. |
| `org.springframework.ai.chat.client.DefaultChatClient$DefaultChatClientRequestSpec` | `user(String)` and `call()`, on assignment of the user text and construction of `DefaultCallResponseSpec`. |
| `org.springframework.ai.chat.client.DefaultChatClientUtils` | `toChatClientRequest`, where the system message is added to `processedMessages`. |
| `org.springframework.ai.chat.client.DefaultChatClient$DefaultCallResponseSpec` | `chatResponse()` or `content()`, then `doGetObservableChatClientResponse` at `advisorChain.nextCall(...)`. |
| `org.springframework.ai.chat.client.advisor.ChatModelCallAdvisor` | `adviseCall`, at `this.chatModel.call(...)`. |
| `org.springframework.ai.openai.OpenAiChatModel` | `internalCall`, at the SDK invocation, and `toChatResponse`, at construction of the generation list. |
| `org.springframework.ai.openai.http.okhttp.SpringAiOpenAiHttpClient` | `execute`, at `call.execute()`. |

Inspect local variables in the debugger. Screenshots, logs and shared debugger captures can contain provider credentials or private prompts.
