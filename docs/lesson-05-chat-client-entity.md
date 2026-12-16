# Lesson 05 · ChatClient entity mapping

The explicit path creates `BeanOutputConverter<ConceptExplanation>`, obtains `getFormat()`, appends the instructions to the final user message, calls `ChatModel.call(Prompt)` once and converts the returned assistant text. The question and JSON schema are concrete message text. They are never evaluated as template source.

The fluent path uses the client's existing configured model and shows the wrapper that Spring AI 2.1.0 provides.

```java
org.springframework.ai.chat.client.ResponseEntity<ChatResponse, ConceptExplanation> result =
        chatClient.prompt()
                .user(message)
                .call()
                .responseEntity(ConceptExplanation.class);
```

`entity(ConceptExplanation.class)` returns only the object. `responseEntity(ConceptExplanation.class)` returns Spring AI's `ResponseEntity<R,E>` with `response()` and `entity()`. The framework constructs a `BeanOutputConverter` for a class or parameterized type. The overload accepting a `StructuredOutputConverter` uses the converter supplied by the caller. This is a separate API from Spring MVC's HTTP response class. [ChatClient source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-client-chat/src/main/java/org/springframework/ai/chat/client/ChatClient.java)

The terminal operation invokes the model. `DefaultCallResponseSpec.doResponseEntity` stores the converter format in request context, runs the chain, reads the first assistant generation and converts it. `ChatModelCallAdvisor.augmentWithFormatInstructions` applies the formatting instructions before the model call. The typed wrapper carries the original response, so `ChatResponses.describe` can extract usage and finish reason without another terminal operation. Treat separate terminal calls to `content()`, `chatResponse()` or `entity()` as separate invocations. [DefaultChatClient source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-client-chat/src/main/java/org/springframework/ai/chat/client/DefaultChatClient.java) · [ChatModelCallAdvisor source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-client-chat/src/main/java/org/springframework/ai/chat/client/advisor/ChatModelCallAdvisor.java)
