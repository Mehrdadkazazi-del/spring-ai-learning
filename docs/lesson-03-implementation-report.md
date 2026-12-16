# Lesson 03 implementation report

Lesson 03 adds seven local-development endpoints to the existing Java 21, Spring Boot 4.2.0 and Spring AI 2.1.0 application. The lessons compare direct model requests with the existing fluent client, assemble typed messages, render classpath templates, apply runtime options and demonstrate explicit few-shot context. The app keeps port 8090, the OpenAI-compatible provider, Maven Wrapper 3.9.16, both IntelliJ configurations and the Lesson 02 response contracts.

## Endpoints

All routes below accept `POST` with `Content-Type: application/json`. The app registers the lab controller under `dev`. It registers `PromptLabService` under `dev,openai` when the same model and client properties used by the existing configuration are enabled. The service requires the auto-configured `ChatModel` and the qualified `fiatChatClient`.

| Path under `/api/v1/ai/lab` | Example request |
| --- | --- |
| `/chat-model` | `{"message":"Explain database replication."}` |
| `/chat-client` | `{"message":"Explain database replication."}` |
| `/roles` | `{"role":"JAVA_MENTOR","message":"Explain dependency inversion."}` |
| `/preview` | `{"role":"DATABASE_EXPERT","message":"Explain indexes."}` |
| `/template` | `{"concept":"Database Index","experience":"INTERMEDIATE","language":"Persian"}` |
| `/options` | `{"message":"Explain the Saga pattern.","temperature":0.3,"maxTokens":300,"topP":0.9}` |
| `/few-shot` | `{"message":"چند برداشت موفق امروز داشتیم؟"}` |

Preview returns `{"messages":[{"role":"system","content":"..."},{"role":"user","content":"..."}]}` using the local instructional template. The inference endpoints return the Lesson 02 metadata shape, with `answer`, `model`, `usage`, `finishReason` and `latencyMs`. Valid inference requests in Local mode return HTTP 503. Invalid inputs return HTTP 400 before inference. Routes outside the `dev` profile are absent. The Postman folder adds 14 requests to the eight Lesson 02 requests and marks preview and the three validation requests as local.

The supported roles are `JAVA_MENTOR`, `DATABASE_EXPERT`, `SYSTEM_DESIGN_INTERVIEWER` and `FINANCIAL_ASSISTANT`. Template experience values are `BEGINNER`, `INTERMEDIATE` and `ADVANCED`. Messages share the Lesson 02 limit of 10,000 UTF-16 code units. Template concept and language limits are 200 and 40. Temperature accepts finite values from 0 to 2, top-p accepts finite values in (0, 1], and the optional output cap accepts whole numbers from 1 to 2,048.

## Updated package structure and created files

A plus marks a new file. The base Java package is `com.fiat.spring_ai_learning`.

```text
src/main/java/com/fiat/spring_ai_learning/
├── SpringAiLearningApplication.java
├── config/
│   ├── AiConfig.java
│   └── + PromptLabConfig.java
├── controller/
│   ├── ChatController.java
│   ├── + ChatRequestValidation.java
│   └── + PromptLabController.java
├── dto/
│   ├── ChatRequest.java
│   ├── ChatResult.java
│   ├── ChatMetadataResult.java
│   ├── TokenUsage.java
│   └── prompt/
│       ├── + ChatOptionsRequest.java
│       ├── + DirectChatRequest.java
│       ├── + FewShotChatRequest.java
│       ├── + PromptMessageView.java
│       ├── + PromptPreviewResult.java
│       ├── + RoleChatRequest.java
│       └── + TemplateChatRequest.java
├── exception/GlobalExceptionHandler.java
└── service/
    ├── AiService.java
    ├── + ChatResponses.java
    ├── + FiatChatInstructions.java
    ├── + LabPrompts.java
    └── + PromptLabService.java

src/main/resources/prompts/
├── + explain-concept.st
├── + few-shot-classification.st
└── + system-role.st

src/test/java/com/fiat/spring_ai_learning/
├── + LocalPromptLabTests.java
├── + PromptLabEndpointsTests.java
└── service/
    ├── + ChatClientPromptTests.java
    ├── + PromptLabServiceTests.java
    └── + PromptTemplateTests.java

docs/
├── + lesson-03-chat-client.md
├── + lesson-03-chat-model.md
├── + lesson-03-exercises.md
├── + lesson-03-implementation-report.md
├── + lesson-03-message-hierarchy.md
├── + lesson-03-prompt-templates.md
└── + lesson-03-runtime-options.md
```

## Modified existing files

| File | Reason for the change |
| --- | --- |
| `src/main/java/com/fiat/spring_ai_learning/config/AiConfig.java` | Uses the same system text from `FiatChatInstructions` that the direct lab supplies. The existing model connection, bean name and timeout customizer are retained. |
| `src/main/java/com/fiat/spring_ai_learning/controller/ChatController.java` | Delegates validation to the shared HTTP helper while retaining the two Lesson 02 routes, response records and error descriptions. |
| `src/main/java/com/fiat/spring_ai_learning/service/AiService.java` | Shares metadata extraction and latency logging with the lab. Basic chat still calls `.content()`. |
| `src/main/java/com/fiat/spring_ai_learning/exception/GlobalExceptionHandler.java` | Includes the lab controller in the advice scope so SDK failures and malformed requests use the established sanitized contract. |
| `src/test/java/com/fiat/spring_ai_learning/ChatEndpointsTests.java` | Reuses the existing test-only OkHttp fixture and exposes its captured requests to the lab tests. All Lesson 02 test scenarios remain. |
| `postman/spring-ai-learning.postman_collection.json` | Adds the lab folder while preserving the original requests and base URL. |
| `README.md` | Adds Lesson 03 run instructions and links to the notes and report. |

## What each new class demonstrates

| Class | Concepts |
| --- | --- |
| `PromptLabConfig` | Profile and property gates, bean reuse and a credential-free prompt constructor. |
| `PromptLabController` | HTTP validation before availability checks, explicit routes and optional inference service lookup. |
| `ChatRequestValidation` | Reusable MVC input checks and compatibility with the earlier endpoints. |
| `PromptLabService` | Direct `ChatModel.call(Prompt)`, fluent `CallResponseSpec.chatResponse()`, server-controlled role replacement and request-local options. |
| `LabPrompts` | Classpath template loading, local prompt inspection and explicit message ordering. It depends only on prompt and message types. |
| `FiatChatInstructions` | A shared system instruction for a fair direct-versus-fluent comparison. |
| `ChatResponses` | One synchronous invocation, monotonic timing, safely extracted metadata and sanitized log fields. Direct prompt construction occurs before the measured invocation. |
| `DirectChatRequest`, `FewShotChatRequest` | Distinct REST request contracts for a one-message direct/comparison call and for the few-shot exercise. |
| `RoleChatRequest` | Transport input mapped to a predefined server-side role. |
| `TemplateChatRequest` | Template parameters and an explicit experience vocabulary. |
| `ChatOptionsRequest` | Optional runtime fields and an exact decimal at the HTTP boundary so a fractional token cap can be rejected before conversion. |
| `PromptPreviewResult`, `PromptMessageView` | Application-owned DTOs exposing only the constructed message roles and text. |
| `ChatClientPromptTests` | Captured framework prompts, message order, terminal execution and defaults. |
| `PromptLabServiceTests` | Direct communication, role replacement, rendered text and fictional examples on a fake model. |
| `PromptTemplateTests` | Rendering equivalence, missing variables, delimiter rules and literal parameter values. |
| `LocalPromptLabTests` | Profile isolation, preview without model beans and disabled-service responses. |
| `PromptLabEndpointsTests` | MVC to SDK transport, serialized options, request isolation, validation, provider failure responses and zero-call preview. |

## Framework behavior verified against Spring AI 2.1.0

- `spring-ai-model` supplies `ChatModel.call(Prompt)`, `Prompt(List<Message>)`, the message classes and `ChatOptions.builder()`. The classpath templates use `PromptTemplate(Resource).createMessage(Map)` and `SystemPromptTemplate(Resource).createMessage(Map)`. The renderer tests use `StTemplateRenderer.builder()` and `NoOpTemplateRenderer`.
- `spring-ai-client-chat` supplies `ChatClient.prompt()`, `prompt(String)`, `prompt(Prompt)` and `ChatClientRequestSpec.options(ChatOptions.Builder)`. The installed API accepts a builder here. Older examples passing a built `ChatOptions` or calling the deprecated `getDefaultOptions()` differ from this code, which uses `getOptions()`.
- `spring-ai-openai` supplies `OpenAiChatOptions.builder().maxCompletionTokens(...)` and the adapter that emits `max_completion_tokens`. Its direct request path selects the full supplied options when present. Its fluent path receives effective options after `DefaultChatClientUtils.toChatClientRequest` combines the selected customizer over a copy of the model defaults.
- Fluent `.options(...)` replaces the client customizer slot. `prompt(Prompt)` combines explicit options into the copied client customizer. Tests capture both the model-facing prompt and the provider JSON. They also show that embedded system messages append to the explicit message list, while `.system(...)` replaces the default system text field.
- The module source JARs, class signatures and OpenAI configuration metadata were inspected. The fixture uses root chat sampling and token-cap properties from the installed metadata. The existing `LLM_MODEL` binding and transport configuration were kept. [Spring AI project](https://spring.io/projects/spring-ai) · [2.1.0 framework source tag](https://github.com/spring-projects/spring-ai/tree/v2.1.0) · [OpenAiChatOptions Javadoc](https://docs.spring.io/spring-ai/docs/2.1.x/api/org/springframework/ai/openai/OpenAiChatOptions.html)

## Verification results

| Check | Observed result |
| --- | --- |
| Baseline before edits | All 18 Lesson 02 tests passed through the local JUnit Jupiter engine. The baseline Wrapper attempt was blocked by the same Maven cache and DNS issue. |
| Java compilation | Both source sets compiled using `javac --release 21 -parameters` and the Maven-resolved cached classpath. |
| Automated tests | All 41 passed, including the original 18. The fallback ran the actual JUnit Jupiter 6.1.3 engine and Spring test contexts. It did not use Maven Surefire. |
| `./mvnw clean test` | Attempted with a writable temporary Maven cache and the installed Maven 3.9.16 distribution. Exit 1. `maven-clean-plugin:3.5.0` needed `org.codehaus.plexus:plexus-utils:4.0.2`, which was missing from the cache. Maven Central DNS resolution failed. |
| `./mvnw clean package` | Exit 1 at the same clean-plugin dependency. Packaging remains unverified. |
| `./mvnw dependency:tree -Dincludes=org.springframework.ai` | Exit 1 because Maven could not resolve the `dependency` plugin prefix without Central. The cached Maven model used to compile and run tests resolved the 16 Spring AI artifacts at 2.1.0. |
| Local startup without credentials | Standalone `dev` started with the web application type disabled. The `dev` MVC context also passed MockMvc tests. Tomcat initialized HTTP for `127.0.0.1:8090` but the sandbox rejected opening the socket with `Operation not permitted`. |
| Simulated provider | Verified end to end through Spring AI, the OpenAI Java SDK and an in-process OkHttp interceptor. Tests checked actual JSON, sanitized HTTP failures, optional defaults and single provider invocations with retries disabled in the fixture. |
| Postman | JSON parsed, all eight prior requests matched the original collection, and the 14 new request bodies and collection URL structure were verified. |
| Live GapGPT or GapCode | Unverified. No live provider requests were made. Model access, option acceptance and actual response quality depend on the provider and account. |

## Study order and trade-offs

1. Read `PromptLabConfig` and `PromptLabController` to see the profile gates, validation and where inference is optional.
2. Follow `PromptLabService.chatUsingModel`, then compare `chatUsingClient` and `ChatClientPromptTests`.
3. Read `LabPrompts` and the template and response helpers. Compare the locally previewed role prompt with captured provider JSON.
4. Debug `PromptLabEndpointsTests.runtimeOptionsPreserveModelAndOmittedDefaultsWithoutLeaking` through the framework and transport. Attach Maven's 2.1.0 sources. Use the [exact IntelliJ breakpoints](lesson-03-exercises.md#intellij-source-study-guide).
5. Study the [exercises](lesson-03-exercises.md) and compare [direct and fluent options](lesson-03-runtime-options.md) before introducing any history or state.

The app keeps the requested DTO names and uses four small supporting classes for provider-free prompt construction, prompt reuse, validation and metadata. The portable options builder, fluent template comparison and explicit `prompt(Prompt)` experiments live in tests to keep the HTTP API focused. Role previews contain public lab instructions, and system text remains a behavioral instruction. The few-shot response is plain model text, so an out-of-category answer is possible and is not used for routing. The standard Maven and socket checks remain limited by this environment as recorded above.
