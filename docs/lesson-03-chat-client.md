# Lesson 03 · ChatClient

`org.springframework.ai.chat.client.ChatClient` is a standalone fluent interface implemented by `DefaultChatClient`. It holds a `ChatModel` through its request defaults. Its nested interfaces include `Builder`, `ChatClientRequestSpec`, `CallResponseSpec` and `StreamResponseSpec`. Creating a request spec copies defaults so an individual request can supply new text or options. The singleton used by the app carries one default Fiat system instruction and no default user message or client-level options. [ChatClient source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-client-chat/src/main/java/org/springframework/ai/chat/client/ChatClient.java)

| Overload | Actual 2.1.0 behavior |
| --- | --- |
| `prompt()` | Copies the default request spec. Calling `.user(String)` sets the fluent user field for this request. |
| `prompt(String)` | Wraps the string in `new Prompt(String)`, then delegates to `prompt(Prompt)`. The resulting user message is in the explicit message list. A default fluent user field, when configured, can still appear after it. |
| `prompt(Prompt)` | Appends the supplied instructions to the copied explicit message list and combines supplied options with the copied client customizer when one exists. Default fluent system and user fields are still rendered around the list. An embedded `SystemMessage` therefore can coexist with the default system message. |

`DefaultChatClientUtils.toChatClientRequest` assembles the fluent system field, explicit message list and fluent user field in that order. `ChatClientPromptTests` captures the resulting `Prompt` with a test-only default user field. `PromptLabEndpointsTests.explicitPromptAddsASystemMessageWhereFluentSystemOverridesTheDefault` captures actual SDK JSON. In the role endpoint, `.system(roleText)` replaces the fluent default system text for that request. It yields one system message because the service adds no embedded system message.

`ChatClientRequestSpec.call()` prepares the request and a `CallResponseSpec`. The network request begins when the advisor chain reaches `ChatModel.call(Prompt)` after a terminal method is invoked. `CallResponseSpec.content()` executes the chain and extracts the first generation's text. `CallResponseSpec.chatResponse()` executes the chain and returns the `ChatResponse`. Calling both executes the chain twice. The direct `ChatModel.call(Prompt)` executes synchronously and returns `ChatResponse` without a separate terminal accessor. [DefaultChatClient source](https://github.com/spring-projects/spring-ai/blob/v2.1.0/spring-ai-client-chat/src/main/java/org/springframework/ai/chat/client/DefaultChatClient.java)

The built-in `ChatModelCallAdvisor` is the bridge from the client to the model. The lab supplies no custom advisors. The [runtime options guide](lesson-03-runtime-options.md) traces how the request options are applied before that bridge.
