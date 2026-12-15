# Lesson 02 exercises

Use the Local run configuration for diagnostics and validation. Use the OpenAI configuration or debug the provider-interceptor tests when an exercise needs a model response.

1. Change the system message in `AiConfig`. Add one harmless formatting instruction and observe whether it appears in the outgoing prompt and affects the reply.
2. Run the two independent conversation requests from Postman. Inspect both outgoing message lists and explain what the second request actually knows.
3. Set `SPRING_AI_CHAT_CLIENT_ENABLED=false` in a local copy of the OpenAI run configuration. Compare the condition report and API response with the normal OpenAI startup.
4. Inspect `/actuator/beans` in each launch configuration. Find the application service, the framework builder and the application client. Record their scopes and dependencies.
5. Inspect `/actuator/conditions` with `dev` and with `dev,openai`. Find the model and client entries and compare the reported property conditions.
6. Follow `content()` and `chatResponse()` in the debugger. Compare the data each terminal operation returns. Use the stub's captured request count to verify the number of HTTP attempts, with retries disabled in the test.
7. Debug a request from the controller to the SDK. At each breakpoint, identify the object carrying the system text, user text and requested model. On the way back, find where usage becomes available.
8. Retrieve `ChatClient.Builder` twice from the same application context. Record each object identity and compare it with two lookups of `fiatChatClient`. Explain what changes when one builder is injected into a singleton.

## Technical interview questions

- How does a BOM differ from a starter? Which one adds dependencies to the classpath?
- How does Spring Boot discover auto-configuration candidates, and what makes one back off?
- What is the difference between binding configuration properties and creating a model bean?
- How does prototype scope behave when a dependency is injected into a singleton?
- What belongs in the application-owned `ChatClient` configuration, and what belongs in the provider-specific model?
- Which fluent operations prepare the request, and which execute it?
- Why should the service use a monotonic clock for latency?
- How do you distinguish missing token usage from zero tokens?
- Why should a provider's HTTP 401 map to a gateway error for callers of this API?
- Which parts of the request path can be tested using a synthetic provider response?
