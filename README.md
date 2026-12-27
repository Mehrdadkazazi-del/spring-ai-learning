# Spring AI Learning

Lesson 02 introduces Spring AI auto-configuration and synchronous chat through an OpenAI-compatible provider. It is the first model integration for the Fiat financial AI learning project.

| Component | Version |
| --- | --- |
| Java target | 21 |
| Spring Boot | 4.2.0 |
| Spring AI | 2.1.0, managed by the Spring AI BOM |
| Maven Wrapper distribution | 3.9.16 |
| Web stack | Spring MVC and Actuator |

## Run locally

The server listens on `127.0.0.1:8090`. Open the repository as a Maven project in IntelliJ IDEA, select JDK 21 or a compatible newer JDK, and reload the Maven project.

- **Spring AI Learning - Local** activates `dev`. It starts without credentials and exposes the Actuator endpoints used in the lesson. Valid chat requests return HTTP 503 with `AI chat is disabled.` Invalid requests still return HTTP 400.
- **Spring AI Learning - OpenAI** activates `dev,openai`. It adds the chat model, client and service. This configuration presets GapGPT's base URL (`https://api.gapgpt.ir/v1`) and chat model (`gpt-4o-mini`). Set `LLM_API_KEY` locally before running it. [GapGPT Chat Completions example](https://aigap.app/platform-v2/docs/use-cases/openwebui)

The OpenAI configuration reads `LLM_API_KEY` from `gapgpt.local.properties` in the project root. This file is Git-ignored. For an environment-based setup, duplicate **Spring AI Learning - OpenAI** in **Run → Edit Configurations**, clear **Store as project file** in the duplicate, and add `LLM_API_KEY` under **Environment variables**. Edit `LLM_BASE_URL` and `LLM_MODEL` in the same list to use another provider or model. [IntelliJ environment variables](https://www.jetbrains.com/help/idea/program-arguments-and-environment-variables.html)

Run the equivalent profiles with the Maven Wrapper.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

```bash
export LLM_BASE_URL='https://provider.example/v1'
export LLM_MODEL='replace-with-the-model-id-issued-by-your-provider'
read -rsp 'Provider API key: ' LLM_API_KEY
echo
export LLM_API_KEY
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev,openai
```

## Configure GapCode or another compatible provider

Use the values from the provider's account settings or API documentation. GapCode's URL, supported models and compatibility with the SDK's Chat Completions request format must be confirmed with GapCode.

| Environment variable | Value |
| --- | --- |
| `LLM_BASE_URL` | Full OpenAI-compatible API base, with the path prefix required by the provider. For a provider whose endpoint is `https://provider.example/v1/chat/completions`, use `https://provider.example/v1`. |
| `LLM_API_KEY` | API key issued by the provider. Pass it through the local environment or secret store. |
| `LLM_MODEL` | Exact API model identifier issued by the provider. |

The SDK appends `/chat/completions` to the configured path. The app preserves the provider's prefix and rejects repeated `v1` path segments and a `/chat/completions` suffix. A trailing slash is accepted. The transport uses a five-second connect timeout, a 25-second request timeout per attempt and at most one SDK retry after the first attempt for eligible failures. Eligible retries may increase the elapsed time. [Spring AI OpenAI chat reference](https://docs.spring.io/spring-ai/reference/2.1-SNAPSHOT/integrations/models/openai/chat.html)

## REST API

| Method and path | Behavior |
| --- | --- |
| `POST /api/v1/ai/chat` | Returns `answer`. |
| `POST /api/v1/ai/chat/metadata` | Returns `answer`, `model`, `usage`, `finishReason` and `latencyMs`. |
| `GET /actuator/health` | Returns application health. |
| `GET /actuator/beans` | Lists registered beans and their scopes with the `dev` profile. |
| `GET /actuator/conditions` | Shows auto-configuration matches with the `dev` profile. |

Send `Content-Type: application/json` and a JSON object such as `{"message":"What is Spring AI?"}`. The MVC boundary accepts one nonblank message of at most 10,000 Java UTF-16 code units. Unavailable response fields are JSON `null`. Omitted token usage is returned as `"usage": null`. A successful provider response with no assistant text can return HTTP 200 with a null answer. `latencyMs` is measured locally and includes the synchronous SDK work. Requests are independent and each receives the default system message.

Use **Import** in Postman and select [the collection](postman/spring-ai-learning.postman_collection.json). It already sets `baseUrl` to `http://localhost:8090`. Start **Local** to try health, diagnostics, and validation. Start **OpenAI** to try chat and the two independent messages.

## Troubleshooting

| Symptom | Check |
| --- | --- |
| Guice `ArtifactHandlerManager` injector error | Select IntelliJ's **Bundled (Maven 3)** or use the project's Maven 3.9.16 wrapper and reload Maven. |
| IntelliJ reports JVM target 5 | Reload Maven, verify the module bytecode target is 21, and verify a Java SDK is selected. |
| Port 8090 is occupied | Stop your other instance or temporarily select a free port, then update the Postman `baseUrl`. |
| HTTP 400 | Supply a nonblank `message` within the input limit and send valid JSON. |
| HTTP 502 | Check the API base, model ID, key and provider access. Provider 401/403 is returned as 502 because the app owns the upstream credentials. |
| HTTP 503 | The chat integration is disabled, or the provider is unavailable or rate limiting requests. Read the Problem Details `detail` field. |
| HTTP 504 | The provider timed out. Check connectivity and provider status. |
| Missing dependency or plugin | Allow the Maven Wrapper and Maven Central downloads, then reload Maven. |

`beans` and `conditions` are enabled only by `dev`. Use that profile on the loopback interface for local learning. `env` and `configprops` are outside the exposure list.

## Lesson 03 · Prompt and ChatModel labs

The seven lab endpoints under `/api/v1/ai/lab` are available with `dev`. Select **Spring AI Learning - Local** for prompt preview and request validation. Select **Spring AI Learning - OpenAI** for the six inference routes. In Postman, open **Lesson 03 - Prompt and ChatModel Labs**. Requests labelled **(local)** run without credentials or provider calls.

- [Direct ChatModel](docs/lesson-03-chat-model.md) and [Message hierarchy](docs/lesson-03-message-hierarchy.md)
- [Prompt templates](docs/lesson-03-prompt-templates.md) and [ChatClient overloads](docs/lesson-03-chat-client.md)
- [Runtime options](docs/lesson-03-runtime-options.md)
- [Exercises and IntelliJ source study guide](docs/lesson-03-exercises.md)
- [Implementation report and endpoint examples](docs/lesson-03-implementation-report.md)

## Lesson 02 notes

- [Architecture](docs/lesson-02-architecture.md)
- [Auto-configuration](docs/lesson-02-autoconfiguration.md)
- [Request lifecycle and IntelliJ breakpoints](docs/lesson-02-request-lifecycle.md)
- [Exercises and interview questions](docs/lesson-02-exercises.md)

Run the automated checks with `./mvnw clean test`. They exercise MVC through MockMvc and use an in-process interceptor for the provider response. They require no provider account or network access to an LLM.

## Lesson 04 · Advanced prompt engineering

The development lab at `/api/v1/ai/engineering` adds versioned assistant prompts, zero/one/few-shot classification, fictional fixture grounding, synthetic injection scenarios, token budgeting and deterministic checks. With `dev`, preview and budget work without provider credentials. Add `openai` for inference. A successful version comparison performs two model invocations and can consume provider credits.

Import the updated Postman collection and open **Lesson 04 - Advanced Prompt Engineering**. Start with the two local previews.

- [Prompt design](docs/lesson-04-prompt-engineering.md), [composition](docs/lesson-04-prompt-composition.md) and [grounding](docs/lesson-04-context-grounding.md)
- [Prompt safety](docs/lesson-04-prompt-safety.md), [token budgets](docs/lesson-04-token-budget.md) and [evaluation](docs/lesson-04-prompt-evaluation.md)
- [Exercises and IntelliJ breakpoints](docs/lesson-04-exercises.md) and [implementation report](docs/lesson-04-implementation-report.md)

## Lesson 05 · Structured output

Start **Spring AI Learning - Local** and open the **Lesson 05 — Structured Output** Postman folder. The schema, format, conversion and validation requests under `/api/v1/ai/structured` run with `dev` alone. Inference uses the existing `dev,openai` configuration. The native examples request provider features whose GapGPT compatibility remains unverified.

- [Lesson walkthrough and endpoint contracts](docs/lesson-05-structured-output.md)
- [IntelliJ source study](docs/lesson-05-source-study.md) and [exercises](docs/lesson-05-exercises.md)
- [Implementation and verification report](docs/lesson-05-implementation-report.md)

## Lesson 06 · Session memory

The development lab at `/api/v1/ai/memory` uses a separate ChatClient with Spring AI 2.1.0 session advisors. With `dev`, read or delete session history without credentials. With `dev,openai`, send successive messages using the same conversation ID and compare them with ordinary stateless chat.

Open **Lesson 06 — Session Memory** in the existing Postman collection. See the [endpoint contracts, context window and IntelliJ breakpoints](docs/lesson-06-session-memory.md).

## Lesson 07 · Persistent session memory

Add the `postgres-memory` profile to store Lesson 06 sessions in the dedicated PostgreSQL database on port 5433. With `dev,postgres-memory`, history and deletion work without a model. Add `openai` to chat through the existing provider configuration.

The [Lesson 07 guide](docs/lesson-07-persistent-memory.md) covers Docker Compose setup, the two PostgreSQL IntelliJ configurations, the Postman restart exercise, and opt-in integration tests.

## Lesson 08 · Embeddings and semantic search

Enable the optional `embedding` profile to generate vectors, compare text, index documents, and retrieve similar documents through `/api/v1/ai/embedding`. Configure a separate OpenAI-compatible embedding provider with `EMBEDDING_*` variables. The lesson defaults to in-memory storage. Add `vector-postgres` to use the dedicated pgvector database on localhost port 5434.

The [Lesson 08 guide](docs/lesson-08-embeddings.md) covers provider setup, PostgreSQL inspection, and the English and Persian exercises in **Lesson 08 — Embeddings and Semantic Search** in Postman.

## Lesson 09 · Document processing, chunking, and ETL

Upload a UTF-8 TXT or text-based PDF to `POST /api/v1/ai/etl/preview` to inspect its chunks and metadata locally. `POST /api/v1/ai/etl/ingest` uses the Lesson 8 `embedding` profile and its vector store to make those chunks searchable.

Open **Lesson 09 — Document Processing, Chunking, and ETL** in Postman. The [Lesson 09 guide](docs/lesson-09-document-etl.md) includes sample files, curl requests, and a Lesson 8 search exercise.

## Lesson 10 · Manual Retrieval-Augmented Generation

Use the `embedding` profile to retrieve Lesson 9 chunks with `POST /api/v1/ai/rag/retrieve` and inspect their prompt with `POST /api/v1/ai/rag/preview`. Add `openai` to generate a grounded answer with `POST /api/v1/ai/rag/ask` when retrieval finds evidence.

Open **Lesson 10 - Manual RAG** in Postman for ingestion, retrieval settings, English and Persian questions, and a normal chat comparison. The [Lesson 10 guide](docs/lesson-10-manual-rag.md) covers configuration, response examples, and IntelliJ breakpoints.

## Lesson 11 · Spring AI RAG Advisors

With `embedding,openai`, use `/api/v1/ai/rag/advisor/ask` for a request-level `QuestionAnswerAdvisor`, `/default` for a dedicated client with fixed retrieval settings, and `/filter` to search by Lesson 9 category or source ID.

Open **Lesson 11 - RAG Advisors** in Postman and compare it with manual RAG using the same sample documents and search settings. The [Lesson 11 guide](docs/lesson-11-rag-advisors.md) traces the advisor chain and explains what happens when retrieval is empty.

## Lesson 12 · Advanced RAG

Use `RetrievalAugmentationAdvisor` to compose query rewriting, expansion, vector retrieval, document joining, local reranking, and context augmentation. The `/api/v1/ai/rag/advanced` endpoints let you inspect individual stages and enable them independently in `/ask`.

Open **Lesson 12 - Advanced RAG** in Postman to load the fictional Lesson 9 documents and compare Lessons 10–12. The [Lesson 12 guide](docs/lesson-12-advanced-rag.md) covers the pipeline, provider profiles, model calls, and IntelliJ breakpoints.
