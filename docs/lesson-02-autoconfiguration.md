# Lesson 02 auto-configuration

## Maven and the starter

The POM imports `org.springframework.ai:spring-ai-bom:2.1.0` under `dependencyManagement`. This supplies managed versions. The actual dependency on `spring-ai-starter-model-openai` pulls in the model implementation, chat client, model auto-configuration and client auto-configuration. The starter also brings support modules transitively, including chat memory and tool infrastructure. The lesson attaches no memory advisors and disables automatic tool advisor registration. Inspect the module POM and compare it with Maven's resolved tree. [Spring AI project](https://spring.io/projects/spring-ai) · [2.1.0 OpenAI starter POM](https://github.com/spring-projects/spring-ai/blob/v2.1.0/starters/spring-ai-starter-model-openai/pom.xml)

## What the installed 2.1.0 code does

1. Spring Boot discovers candidates from `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` inside the OpenAI and chat-client auto-configuration JARs.
2. `org.springframework.ai.model.openai.autoconfigure.OpenAiChatAutoConfiguration` uses `@EnableConfigurationProperties` for `OpenAiCommonProperties` and `OpenAiChatProperties`. Spring binds external settings to those property types. The class checks `spring.ai.model.chat=openai` and matches when that property is absent. Its bean method also checks `spring.ai.openai.chat.api=chat-completions` or absence and backs off if its bean already exists. The separate Responses configuration matches the `responses` API option.
3. `OpenAiConnectionDetailsConfiguration` supplies property-backed connection details when the app has not supplied a bean. This lesson supplies validated `OpenAiConnectionDetails`. `OpenAiAutoConfigurationUtil.resolveCommonProperties` resolves those details along with common and model-specific properties. `OpenAiSetup` constructs the SDK clients and the model factory creates the `OpenAiChatModel`. The app uses that auto-configured model.
4. `org.springframework.ai.model.chat.client.autoconfigure.ChatClientAutoConfiguration` checks for the `ChatClient` class and reads `spring.ai.chat.client.enabled`, which defaults to enabled in the framework. Its `chatClientBuilder` bean method requires a `ChatModel`, is guarded by `@ConditionalOnMissingBean`, and has `@Scope("prototype")`. Each lookup or new injection point obtains a fresh builder. Injecting it once into a singleton does not give that singleton a new builder on each method call.
5. The application's singleton `AiConfig.fiatChatClient` invokes `defaultSystem(...).build()`. `AiConfig.aiService` injects that named client. Activating only `dev` leaves both the chat model selector and builder disabled.

These statements describe the installed source and metadata. The diagram groups classpath discovery, property processing and factory calls into one teaching sequence. It omits unrelated Boot and Spring AI beans and should not be read as a complete bean creation order.

```mermaid
sequenceDiagram
    participant Boot as Spring Boot
    participant Model as OpenAiChatAutoConfiguration
    participant Builder as ChatClientAutoConfiguration
    participant App as AiConfig
    Boot->>Boot: Discover AutoConfiguration.imports and evaluate conditions
    Boot->>Model: Bind enabled OpenAI properties
    Model->>App: Resolve the validated OpenAiConnectionDetails
    Model-->>Boot: Register OpenAiChatModel with OpenAI SDK clients
    Boot->>App: Instantiate fiatChatClient singleton
    App->>Builder: Resolve a ChatClient.Builder prototype
    Builder->>Model: Use the ChatModel bean
    Builder-->>App: Return a fresh configured builder
    App-->>Boot: Return fiatChatClient and wire AiService
```

The OpenAI JAR metadata lists `spring.ai.openai.base-url`, `api-key`, `timeout`, `max-retries`, `chat.api` and `chat.options.model` under the corresponding prefixes. The model selectors are also visible in `SpringAIModelProperties` and the model factory conditions, including `spring.ai.model.decision`. The application uses the properties in `application.properties` and does not rely on the Spring AI 1.x retry configuration. [OpenAI auto-configuration source](https://github.com/spring-projects/spring-ai/tree/v2.1.0/auto-configurations/models/spring-ai-autoconfigure-model-openai) · [ChatClient auto-configuration API](https://docs.spring.io/spring-ai/docs/2.1.x/api/org/springframework/ai/model/chat/client/autoconfigure/ChatClientAutoConfiguration.html) · [Spring AI reference](https://docs.spring.io/spring-ai/reference/)

For an exercise, set `SPRING_AI_CHAT_CLIENT_ENABLED=false` in the OpenAI run configuration. The model can still exist, while the builder, singleton client and service are absent. A valid chat request then gets HTTP 503.
