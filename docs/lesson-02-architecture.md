# Lesson 02 architecture

The project uses a synchronous request path. Each valid HTTP request creates a fresh prompt from the shared client defaults and the incoming message.

| Package | Class | Responsibility |
| --- | --- | --- |
| Root | `SpringAiLearningApplication` | Bootstraps Spring Boot and enables package scanning and auto-configuration. |
| `config` | `AiConfig` | Validates provider connection settings, configures the connect timeout, builds `fiatChatClient` using the framework builder and registers the service when chat is enabled. |
| `controller` | `ChatController` | Reads and validates JSON, checks provider availability and returns DTOs. Its constructor receives a Spring `ObjectProvider<AiService>` so routes exist in both profiles. |
| `service` | `AiService` | Receives one `ChatClient` through its constructor, executes the selected terminal operation, measures elapsed time and maps response metadata. |
| `dto` | `ChatRequest` | Records the incoming message and declares the input length limit. |
| `dto` | `ChatResult` | Carries the basic answer. |
| `dto` | `ChatMetadataResult` | Carries the answer, model, usage, finish reason and measured milliseconds. |
| `dto` | `TokenUsage` | Carries nullable provider-reported token counts. |
| `exception` | `GlobalExceptionHandler` | Maps MVC input errors, OpenAI SDK failures and unexpected errors to sanitized Problem Details. |

```mermaid
flowchart LR
    Postman --> ChatController
    ChatController -->|ObjectProvider| AiService
    ChatController -. exceptions .-> GlobalExceptionHandler
    AiConfig -->|default system message| FiatClient[fiatChatClient singleton]
    Builder[ChatClient.Builder prototype] --> AiConfig
    AiService --> FiatClient
    FiatClient --> Model[OpenAiChatModel]
    Model --> SDK[OpenAI Java SDK and OkHttp]
    SDK --> Provider[OpenAI-compatible provider]
```

`ChatClient` assembles a prompt and runs an advisor chain. The chain's model advisor calls the portable `ChatModel` interface. `OpenAiChatModel` implements that interface and translates the request and response for the OpenAI SDK. The DTOs keep provider SDK and Spring AI types out of the public JSON contract.

With `dev` alone, the chat controller remains registered and returns a defined 503 for valid chat requests. With `dev,openai`, Spring creates the model and builder, then the app creates a singleton client and service. The service keeps no history. Controller validation is explicit for the single input field and covers missing, null, blank and oversized messages. The request size rule measures Java UTF-16 code units.
