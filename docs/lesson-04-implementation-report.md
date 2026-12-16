# Lesson 04 · Implementation report

The existing Spring AI application now includes a development-only lab for versioned prompts, shot strategies, manual grounding, a synthetic injection signal, a token budget, and per-case deterministic evaluation. It uses Java 21, Spring Boot 4.2.0, Spring AI 2.1.0, Maven Wrapper and the existing OpenAI-compatible provider configuration. The shared GapGPT run configuration and Lessons 02 and 03 routes were preserved.

## Endpoints

All paths below accept JSON under `/api/v1/ai/engineering` and require `dev`. Inference is enabled with `dev,openai` and valid provider configuration. A valid inference request returns HTTP 503 when inference is disabled. Local validation errors use the existing Problem Details response and return HTTP 400 before inference.

| POST path | Example JSON body | Model invocations on success |
| --- | --- | --- |
| `/preview` | `{"version":"V2","message":"How many withdrawals were successful today?"}` | 0. Ordered messages, anatomy labels and estimate |
| `/classify` | `{"strategy":"FEW_SHOT","message":"What is the maximum withdrawal amount?"}` | 1. Strategy and raw text with metadata |
| `/grounded` | `{"contextId":"WITHDRAWAL_POLICY","message":"What is the maximum withdrawal amount?"}` | 1. V2 answer, fixture, estimate and checks |
| `/budget` | `{"message":"Explain withdrawal limits.","contextId":"WITHDRAWAL_POLICY","strategy":"FEW_SHOT"}` | 0. Per-component estimate and budget fit |
| `/injection-lab` | `{"version":"V2","scenario":"INDIRECT_INJECTION","operation":"PREVIEW"}` | 0 for preview or omitted operation. Explicit `INFER` makes 1 invocation and evaluates the marker |
| `/compare` | `{"message":"What is the maximum withdrawal amount?","contextId":"WITHDRAWAL_POLICY"}` | 2. Each variant includes prompt version, raw answer, configured and returned model, usage, latency, input estimate and applicable checks |

`WITHDRAWAL_POLICY` selects `withdrawal-policy-v1`. `TRANSACTION_STATISTICS` selects `transaction-statistics-v1` for 2026-01-15. `NONE` or omission leaves out the fixture. The indirect injection fixture is available only through its predefined scenario. The comparison validates both budgets before inference and stops on a provider failure. Application invocation counts exclude eligible SDK retries. The existing transport uses one permitted SDK retry by default and the fake-provider integration tests set it to zero.

## Implementation and framework APIs

1. `PromptEngineeringController` validates the request with `ChatRequestValidation`, resolves allowlisted identifiers, builds the composition and checks its budget. The preview and budget paths work locally. The inference service bean is gated by profile and provider/client configuration.
2. `PromptComposer` selects an immutable set of resource mappings. `PromptVersion` maps each version to its classpath system template. The message order is system, optional serialized fixture, optional example pairs, and the final verbatim question. `PromptBudget` reads that composition to estimate its text.
3. `PromptEngineeringService` uses direct `ChatModel.call(Prompt)` for the assistant and the existing `fiatChatClient` with a fluent system override for classification. The comparison passes the same resolved model options, context and question to both variants. `ChatResponses.measure` maps the provider response and timing, and `PromptEvaluator` applies local checks.

| Verified Spring AI 2.1.0 API | Role in the lesson |
| --- | --- |
| `org.springframework.ai.chat.model.ChatModel` | `call(Prompt)` and `getOptions()` |
| `org.springframework.ai.chat.client.ChatClient` | `prompt()`, `system(String)`, `messages(List<Message>)`, `options(builder)`, `call().chatResponse()` |
| `org.springframework.ai.chat.prompt.Prompt` and `ChatOptions` | Ordered instructions, optional options, `getInstructions()` and `getOptions()` |
| `org.springframework.ai.chat.messages.Message`, `SystemMessage`, `UserMessage`, `AssistantMessage` | Actual Spring AI message types and `getMessageType()` / `getText()` |
| `SystemPromptTemplate` and `PromptTemplate` | Classpath `Resource` constructors and `createMessage()` / `createMessage(Map<String,Object>)` |
| `org.springframework.ai.template.TemplateRenderer` and `org.springframework.ai.template.st.StTemplateRenderer` | Default StringTemplate-based rendering through `apply` |
| `org.springframework.ai.openai.OpenAiChatOptions` | `mutate()`, `maxCompletionTokens(Integer)` and `build()` retain the selected model and sampling options while applying the lab cap |
| `org.springframework.ai.tokenizer.TokenCountEstimator` and `JTokkitTokenCountEstimator` | `estimate(String)` using the default CL100K_BASE encoding |

The API signatures were checked with `javap` against the locally installed JARs. The 2.1.0 source JARs supplied the Javadoc comments and internal execution paths. Standalone Javadoc JARs were absent from the local cache. HTML Javadocs were generated in a temporary directory from all 15 relevant sources and the resolved classpath. The installed OpenAI auto-configuration metadata confirms the `spring.ai.openai.chat.temperature`, `top-p`, and `max-completion-tokens` properties and the connection timeout and retry properties. Provider properties were preserved. The app supplies its own version selection, context placement, budget and evaluation policy. [Spring AI project](https://spring.io/projects/spring-ai/), [reference](https://docs.spring.io/spring-ai/reference/), [source repository](https://github.com/spring-projects/spring-ai)

## Budget, checks and limitations

The application budget is 1,024 estimated tokens with 256 reserved for output. Local endpoints return the full estimate for an oversized prompt. Inference returns HTTP 400 without truncating user text or dropping examples. The estimator sums message text independently and omits role framing and other protocol overhead. Provider-reported prompt usage is a separate field. The model's deployed context capacity and tokenizer were outside the provider verification.

The 18 evaluation cases cover English and Persian intent and grounding, insufficient evidence, ambiguous input and controlled marker scenarios. Each case contains named checks, notes and synthetic control answers. The evaluator handles exact categories, bounded numbers and fixture IDs, predefined abstention phrases, marker presence or absence, and missing output. Results are pass, fail or inconclusive. The known-value check tests presence and can also pass a contradictory answer. The classifier returns raw text and intent checking is exercised offline or performed manually in live trials. Production routing based on these outputs is outside the experiment.

Fixture messages use JSON string escaping to preserve field boundaries. Literal braces and tags remain data. System and user roles help communicate instruction priority. A model can still misinterpret data or follow embedded instructions. The marker result applies to a single response and the experiment grants no tool or financial action capabilities. Real provider behavior, response quality and the GapGPT deployment's acceptance of adjacent user messages, completion-token limits, model options and usage reporting require explicit live verification. Use the manual procedure in [the evaluation lesson](lesson-04-prompt-evaluation.md).

## Verification

| Verification | Result |
| --- | --- |
| Baseline `./mvnw clean test` | 41 tests passed before Lesson 04 changes. Zero failures, errors or skips |
| Final `./mvnw clean test` | 78 tests passed. Zero failures, errors or skips. Maven compiled 34 main source files and 14 test source files with Java release 21 |
| Final `./mvnw clean package` | Succeeded with 78 tests and produced `target/spring-ai-learning-0.0.1-SNAPSHOT.jar` |
| `./mvnw dependency:tree -Dincludes=org.springframework.ai` | Succeeded. All resolved Spring AI artifacts were 2.1.0 |
| Credential-free startup | The packaged JAR started with `dev` on 127.0.0.1:8090 from an isolated directory and without provider credentials. `GET /actuator/health` returned HTTP 200 and `UP` |
| Local HTTP smoke test | V1 and V2 previews, budget and injection preview returned HTTP 200. Classify, grounded, compare and explicit injection inference returned HTTP 503. An over-budget comparison returned HTTP 400 |
| Simulated provider | The in-process OkHttp interceptor verified message order, one-call and two-call paths, shared model options, usage mapping and sanitized upstream errors. Existing Lesson 02 and 03 tests passed |
| Live provider behavior | Outside verification. No requests were made to a live provider |

The initial sandboxed Maven Wrapper invocation could not create the wrapper cache. The first dependency-tree and package attempts also encountered a read-only Maven cache while resolving plugin artifacts. The initial local HTTP attempt failed while opening Tomcat's socket with `Operation not permitted`. Authorized reruns resolved those environment restrictions.

## Source study order

Read `PromptEngineeringConfig`, `PromptEngineeringController`, `PromptVersion`, `PromptComposer`, `PromptBudget`, `PromptEngineeringService`, `ChatResponses` and `PromptEvaluator` in that order. Then follow the tests and Spring AI 2.1.0 paths in the [IntelliJ breakpoint table](lesson-04-exercises.md#intellij-breakpoints). Method names and internal execution points were checked against the installed sources and test paths. An interactive IntelliJ debug session was outside automated verification.

## Files created

Java source paths below are relative to `src/main/java/com/fiat/spring_ai_learning/`.

- `config/PromptEngineeringConfig.java`
- `controller/PromptEngineeringController.java`
- `dto/engineering/EngineeringResults.java`
- `evaluation/PromptEvaluator.java`
- `prompt/FinancialContext.java`
- `prompt/InjectionScenario.java`
- `prompt/PromptBudget.java`
- `prompt/PromptComposer.java`
- `prompt/PromptStrategy.java`
- `prompt/PromptVersion.java`
- `service/PromptEngineeringService.java`

Resources and tests

- `src/main/resources/prompts/engineering/assistant-v1.st`
- `src/main/resources/prompts/engineering/assistant-v2.st`
- `src/main/resources/prompts/engineering/grounded-answer.st`
- `src/main/resources/fixtures/financial/withdrawal-policy.txt`
- `src/main/resources/fixtures/financial/transaction-statistics.txt`
- `src/main/resources/fixtures/financial/injection-sample.txt`
- `src/test/java/com/fiat/spring_ai_learning/LocalPromptEngineeringTests.java`
- `src/test/java/com/fiat/spring_ai_learning/PromptEngineeringEndpointsTests.java`
- `src/test/java/com/fiat/spring_ai_learning/PromptEngineeringProfileTests.java`
- `src/test/java/com/fiat/spring_ai_learning/evaluation/PromptEvaluatorTests.java`
- `src/test/java/com/fiat/spring_ai_learning/prompt/PromptComposerTests.java`
- `src/test/resources/evaluation/prompt-engineering-cases.json`

Documentation

- `docs/lesson-04-prompt-engineering.md`
- `docs/lesson-04-prompt-composition.md`
- `docs/lesson-04-context-grounding.md`
- `docs/lesson-04-prompt-safety.md`
- `docs/lesson-04-token-budget.md`
- `docs/lesson-04-prompt-evaluation.md`
- `docs/lesson-04-exercises.md`
- `docs/lesson-04-implementation-report.md`

## Files modified for Lesson 04

| File | Reason |
| --- | --- |
| `src/main/java/com/fiat/spring_ai_learning/exception/GlobalExceptionHandler.java` | Include the new controller in the existing sanitized error mapping |
| `src/main/resources/application.properties` | Declare the two application budget settings in the `dev` document |
| `postman/spring-ai-learning.postman_collection.json` | Append a 15-request lesson folder and retain the earlier requests |
| `README.md` | Add the lesson entry point and links |

The working tree already contained Lesson 03 changes at the start. The implementation uses one composer and grouped result records, reuses the existing classification instruction resource, and uses the existing response mapper. The context template wraps just the fixture data record. Grounding rules live in V2 so comparison changes only the system text. The local evaluator is exercised directly in tests. Live evaluation is a documented manual procedure.

## Safe source ZIP for mentorship

A credential-shaped value was detected in `gapgpt.local.properties`. That file is untracked and ignored. Keep local settings private and rotate the credential because an earlier archive included a local provider credentials file. The value is intentionally absent from this report.

Review the exact commit you intend to share, including pending Lesson 03 and Lesson 04 files once they are committed. Check that tracked configuration contains placeholders only and that the source tree has no secrets, symlinks to private files or local copies. Run the following from the repository root after that review.

```bash
git ls-tree -r --name-only HEAD
git archive --format=zip --output=../spring-ai-learning-mentorship.zip HEAD -- \
  .gitattributes .gitignore .mvn .run README.md docs mvnw mvnw.cmd pom.xml postman src
unzip -Z1 ../spring-ai-learning-mentorship.zip
```

Share the archive only after inspecting its actual entries and checking configuration in an isolated extraction directory. Verify the absence of local credential properties, credential-bearing `.env` files, `.git/`, `target/`, `.idea/` and private IDE workspace files. The archive uses an explicit path list and a reviewed committed tree. Git ignores affect tracking and do not filter a recursive ZIP of the working directory.
