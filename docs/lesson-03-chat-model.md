# Lesson 03 · ChatModel

Spring AI 2.1.0 declares `ChatModel extends Model<Prompt, ChatResponse>, StreamingChatModel`. `Model<TReq, TRes>` supplies synchronous `call(TReq)`. `StreamingChatModel` extends `StreamingModel<Prompt, ChatResponse>`, whose contract returns a reactive sequence of response chunks. This lesson uses synchronous calls. `Prompt` implements `ModelRequest<List<Message>>`. `ChatResponse` implements `ModelResponse<Generation>` and its generations expose `AssistantMessage`. [ChatModel source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-model/src/main/java/org/springframework/ai/chat/model/ChatModel.java) · [Chat Model reference](https://docs.spring.io/spring-ai/reference/2.1-SNAPSHOT/models/chat.html)

`PromptLabService.chatUsingModel` constructs a `SystemMessage` and a `UserMessage`, then wraps the ordered messages in a `Prompt`. Injecting the `ChatModel` abstraction keeps that teaching example independent of the concrete provider adapter. Spring Boot supplies `OpenAiChatModel` for this project. The OpenAI adapter translates the typed prompt to a Chat Completions SDK request and the provider result back to Spring AI types.

The direct path explicitly supplies the same Fiat instructions that the singleton client supplies automatically. It goes from the prompt to the model immediately, bypassing the ChatClient request spec, its default message construction, option customizer and advisor chain. The model still owns provider request construction, transport and model-level observations. The no-options constructor lets the adapter select its startup options. [OpenAiChatModel source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/models/spring-ai-openai/src/main/java/org/springframework/ai/openai/OpenAiChatModel.java)

```mermaid
sequenceDiagram
    participant App as PromptLabService
    participant P as Prompt
    participant Model as OpenAiChatModel
    participant SDK as OpenAI Java SDK
    participant Peer as Provider or test interceptor
    App->>P: Construct ordered SystemMessage and UserMessage
    App->>Model: call(Prompt)
    Model->>Model: Resolve options and create SDK request
    Model->>SDK: chat().completions().withRawResponse().create(...)
    SDK->>Peer: POST API prefix + /chat/completions
    Peer-->>SDK: HTTP response
    SDK-->>Model: ChatCompletion and headers
    Model-->>App: ChatResponse with Generation and AssistantMessage
    App->>App: ChatResponses.measure maps the result
```

See the [IntelliJ breakpoint table](lesson-03-exercises.md#intellij-source-study-guide) and debug `PromptLabEndpointsTests.directAndFluentEndpointsSendTheSameDefaultSystemAndUserMessages` to compare both paths using the same interceptor.
