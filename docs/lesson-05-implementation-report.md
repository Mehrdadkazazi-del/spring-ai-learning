# Lesson 05 · Implementation report

Lesson 05 extends the existing Spring Boot application with four offline diagnostics and nine inference endpoints. The application uses Spring AI's real structured output converters and the existing OpenAI-compatible provider integration. The financial portion classifies Persian and English questions and validates fictional fixture references. The REST contracts and study material are in the [lesson walkthrough](lesson-05-structured-output.md), [validation guide](lesson-05-validation.md), and [IntelliJ breakpoint guide](lesson-05-source-study.md).

## Architecture and verified APIs

`StructuredOutputController` establishes the `dev` boundary. `StructuredOutputConfig` registers the local lab and validator with `dev`, and the inference service with `dev,openai` and the existing model/client conditions. The local lab takes types from an enum allowlist. Its Bean converters produce schema and instructions and delegate conversion to Jackson 3. The service uses the same provider client as previous lessons. It returns typed results and metadata derived from one model response per operation. Successful comparisons use two responses.

| Resolved source | Verified API or behavior |
| --- | --- |
| `spring-ai-model:2.1.0` | `StructuredOutputConverter.getFormat/getJsonSchema`, Bean converter class and parameterized type constructors, Map/List converter formats and parsing, `JsonSchemaGenerator.generateForType`. |
| `spring-ai-client-chat:2.1.0` | `entity` and `responseEntity` class/type overloads, Spring AI's `ResponseEntity<ChatResponse,T>`, `EntityParamSpec.useProviderStructuredOutput()`, format handling in the model-call advisor. |
| `spring-ai-openai:2.1.0` | `OpenAiChatOptions.Builder.responseFormat/outputSchema`, `OpenAiChatModel.ResponseFormat`, strict schema serialization through the existing SDK. |
| Resolved dependency tree | Application Jackson 3.1.8, OpenAI Java SDK 4.101.0 with Jackson 2, victools 5.0.0, networknt JSON Schema Validator 3.0.1, Jakarta Validation 3.1.1 and Hibernate Validator 9.1.6.Final. |

The lesson demonstrates prompt-based formatting, native JSON object mode, and strict native JSON Schema mode. The captured request shows that native schema mode avoids sending the converter's full text format. Map returns dynamic JSON object values, list splits comma-delimited text, and a typed JSON collection uses `ParameterizedTypeReference`. The Draft 2020-12 schema expresses required properties, enum values, nested shape and additional-property restrictions. Jakarta Bean Validation adds checks for blank strings, sizes and valid nested instances. Independent semantic rules check clarification consistency and trusted source authorization.

## Files added

- `src/main/java/com/fiat/spring_ai_learning/structured/` contains `StructuredOutputConfig`, `StructuredOutputController`, `StructuredOutputException`, `StructuredOutputLab`, `StructuredOutputMode`, `StructuredOutputService`, `StructuredOutputType`, and `StructuredOutputValidator`.
- Its `dto/` directory contains `StructuredResults`. Its `model/` directory contains `ConceptExplanation`, `NestedExplanation`, `FinancialIntent`, and `GroundedFinancialAnswer`.
- `src/main/resources/prompts/structured/` contains `financial-intent.st` and `grounded-answer.st`.
- Tests include `StructuredOutputConverterTests`, `StructuredOutputValidatorTests`, `StructuredOutputEndpointsTests`, `LocalStructuredOutputTests`, and `StructuredOutputProfileTests`.
- `src/test/resources/evaluation/structured-output-cases.json` contains 22 synthetic cases with per-stage expectations.
- The ten Lesson 05 documents cover the walkthrough, JSON Schema, converters, ChatClient, native modes, validation, financial examples, source study, exercises and this implementation report.

## Existing files touched

- `README.md` and the Postman collection link and demonstrate the lesson. The existing base URL and folders were preserved.
- `GlobalExceptionHandler.java` applies existing shared error mappings to the new controller.
- `PromptComposer.java` exposes the existing fixture composition path for a lesson-specific system message.
- `ChatResponses.java` reuses response measurement for an already-returned ChatClient response without a second inference.
- `pom.xml` already had the uncommitted validation starter when work began. Lesson 05 uses that dependency. Framework versions and runtime configuration were preserved.

## Limits

The fake-provider tests verify serialization and application behavior. GapGPT native support and live model accuracy remain unverified. A valid grounded answer can still cite the right ID and state a wrong fact. Relative periods stay as labels and custom ranges are outside this lesson. ChatClient maps its entity inside the terminal operation before the application can check its output length. The explicit converter path applies the size check before deserialization. Failures do not trigger output repair or semantic retries.

## Source study order

Read the controller and result types first, followed by the models, output type allowlist, lab, validator and service. Debug the converter, `DefaultCallResponseSpec.doResponseEntity`, `ChatModelCallAdvisor.augmentWithFormatInstructions`, `OpenAiChatModel.createRequest`, `ProviderStub.intercept` and the validator with the exact steps in the [IntelliJ source-study guide](lesson-05-source-study.md).

## Verification

The pre-change baseline was 78 tests, all passing. The final `./mvnw clean test` ran 120 tests with zero failures, errors or skips. This includes all 78 previous tests and 42 Lesson 05 tests, including the 22-case dataset. The dataset checks Spring AI conversion and application validation on synthetic responses. It provides no live model accuracy estimate.

| Command | Result |
| --- | --- |
| `./mvnw clean test` | Baseline 78 tests passed. Final run 120 tests passed. |
| `./mvnw clean package` | 120 tests passed and the executable JAR was repackaged. |
| `./mvnw dependency:tree` | Resolved the existing Java 21, Spring Boot 4.2.0 and Spring AI 2.1.0 stack and the dependencies listed above. |
| `git diff --check` | Passed. A separate whitespace check also covered untracked lesson files. |
| `git status --short` | Listed the lesson changes and the pre-existing validation dependency edit. |
| `java -jar target/spring-ai-learning-0.0.1-SNAPSHOT.jar --spring.profiles.active=dev --server.port=0` | Started with provider variables unset, using a local smoke harness. Verified health, all four local routes and both existing preview labs over loopback. Existing chat and structured entity inference returned their expected 503 responses. |

The default sandbox initially blocked Tomcat from creating a loopback socket. The approved loopback run completed successfully. The Postman collection parsed successfully, all 23 new request bodies are valid JSON, and the prior collection entries and base URL match the original. Existing application properties, fixtures and IntelliJ configurations were preserved. Git ignore and tracked-path checks confirmed that the local credential file, IDE state and build output are excluded. No commit, push or live inference was performed.
