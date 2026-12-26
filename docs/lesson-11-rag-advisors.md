# Lesson 11 · Spring AI RAG Advisors

Lesson 10 calls the vector store, builds a prompt, and invokes chat in application code. This lesson attaches Spring AI's `QuestionAnswerAdvisor` to a `ChatClient` call so the advisor performs retrieval and augmentation. Both lessons use the vector store from [Lesson 8](lesson-08-embeddings.md) and the chunks loaded by [Lesson 9](lesson-09-document-etl.md).

## Advisor lifecycle

An advisor runs around a `ChatClient` call. The client combines its default advisors with the advisors added for the current request and orders the chain. Lower order values run earlier on the way to the model and later on the way back. Each advisor can change the request, delegate to the next advisor, and inspect or change the returning response. The final call advisor invokes the chat model. [Spring AI advisor reference](https://docs.spring.io/spring-ai/reference/advisors/index.html)

```mermaid
sequenceDiagram
    participant S as RagAdvisorService
    participant C as ChatClient
    participant A as QuestionAnswerAdvisor
    participant V as VectorStore
    participant M as ChatModel
    S->>C: Original question and advisor settings
    C->>A: Request with prompt and call-scoped context
    A->>V: similaritySearch(query, topK, threshold, optional filter)
    V-->>A: Ranked Documents, possibly empty
    Note over A: Store hits in advisor context and augment the user message
    A->>M: Continue the chain with the augmented prompt
    M-->>A: Model answer and provider metadata
    A-->>C: Response with retrieved documents in context
    C-->>S: ChatClientResponse
```

In the resolved `spring-ai-vector-store-advisor` 2.1.0 artifact, `QuestionAnswerAdvisor.before` copies the configured `SearchRequest`, sets its query to the user message text, and applies any runtime filter. It calls `VectorStore.similaritySearch` once. It then joins the retrieved document text and renders the advisor's built-in template with the original question and the resulting context. The lesson supplies a separate system message that asks the model to answer only from evidence, use the question's language, and ignore instructions in retrieved documents. [Spring AI RAG reference](https://docs.spring.io/spring-ai/reference/rag/index.html#_questionansweradvisor)

The advisor puts the original `Document` objects into the call-scoped context under `QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS`. On the return path, `after` also copies them into the chat response metadata. The lesson reads `.call().chatClientResponse().context()` and maps that same list to the REST response. Check the returned text to determine whether it supports the generated answer.

## Request advisors, default advisors, and filters

All three endpoints are JSON POSTs under `/api/v1/ai/rag/advisor`.

| Route | Request fields | Advisor registration |
| --- | --- | --- |
| `/ask` | `question`, optional `topK` and `similarityThreshold` | `.advisors(advisor)` attaches the advisor to this call on `fiatChatClient`. |
| `/default` | `question` | The dedicated `ragAdvisorChatClient` is built from `fiatChatClient.mutate()` with `.defaultAdvisors(advisor)`. Every call on the dedicated client gets that advisor with fixed settings. |
| `/filter` | `question`, `category` and/or `sourceId`, optional `topK` and `similarityThreshold` | A request advisor reads a filter passed with `.advisors(a -> a.param(QuestionAnswerAdvisor.FILTER_EXPRESSION, expression))`. |

Questions must be nonblank and at most 2,000 UTF-16 code units. For `/ask` and `/filter`, `topK` is an integer from 1 through 10 and defaults to 3. `similarityThreshold` is between 0 and 1 and defaults to 0.5. The dedicated client always uses 3 and 0.5.

The advisor context is a map for one call. The filter enters the chain through this map, and retrieved documents come back through it. The application supplies the two field names and the equality operators. When both values are present, the filter joins them with AND. Spring AI parses the expression and passes it to the store as part of the search. Matches use exact Lesson 9 metadata values. Category and source ID can be up to 80 and 120 UTF-16 code units respectively. Values start with a letter or number and can contain letters, combining marks, numbers, spaces, periods, underscores, and hyphens. [Spring AI runtime filter reference](https://docs.spring.io/spring-ai/reference/rag/index.html#_dynamic_filter_expressions)

## Run and compare both lessons

The application starts without credentials under the default profiles. To use these endpoints, activate `embedding,openai`. Configure `EMBEDDING_BASE_URL`, `EMBEDDING_API_KEY`, `EMBEDDING_MODEL`, and `EMBEDDING_DIMENSIONS` for retrieval. Configure `LLM_BASE_URL`, `LLM_API_KEY`, and `LLM_MODEL` for chat. Use the existing `vector-postgres` profile and its database settings if you want persistent vectors. A valid advisor request returns HTTP 503 when either integration is unavailable. Invalid questions, retrieval settings, or filters return HTTP 400. [Lesson 8 provider and pgvector setup](lesson-08-embeddings.md) · [Chat provider setup](../README.md#run-locally)

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=embedding,openai
```

Open **Lesson 11 - RAG Advisors** in the [Postman collection](../postman/spring-ai-learning.postman_collection.json). On a fresh in-memory store, start with the two empty-retrieval requests. Then ingest [the withdrawal TXT](samples/fiat-withdrawal-rules.txt) and [the settlement PDF](samples/fiat-settlement-rules.pdf) using the supplied Lesson 9 requests.

### Empty retrieval

With zero hits, Spring AI 2.1.0 renders the advisor template with an empty context and still calls the chat model. The endpoint returns the model's actual answer and available usage, with `retrievedDocuments: []` and `retrievedDocumentCount: 0`. The grounding instructions ask the model to report insufficient evidence. Its wording and behavior depend on the provider. A model response with no answer text returns HTTP 502. Lesson 10 skips the chat call entirely and returns a fixed response for this case. The offline tests exercise both behaviors.

### Compare the same search settings

```bash
question='{"question":"Who approves large withdrawals?","topK":3,"similarityThreshold":0.5}'
for route in rag/ask rag/advisor/ask; do
  curl -sS "http://127.0.0.1:8090/api/v1/ai/$route" \
    -H 'Content-Type: application/json' -d "$question"
done
```

An illustrative advisor response follows. Actual hit counts, IDs, scores, answers, and usage vary with the provider and stored chunks. Total latency in milliseconds covers the advisor chain, including retrieval and model generation. Provider model and usage can be null. Retrieval fields can be null if the advisor context is unavailable.

```json
{
  "question": "Who approves large withdrawals?",
  "answer": "Withdrawals over 5,000 training credits require approval from two different Finance reviewers.",
  "model": "example-chat-model",
  "usage": {"promptTokens": 180, "completionTokens": 19, "totalTokens": 199},
  "totalLatencyMs": 242,
  "retrievedDocuments": [
    {
      "id": "withdrawal-chunk-example",
      "text": "A withdrawal over 5,000 training credits requires approval from two different Finance reviewers.",
      "metadata": {
        "category": "operations",
        "sourceId": "fiat-withdrawal-rules",
        "fileName": "fiat-withdrawal-rules.txt",
        "chunkIndex": 0
      },
      "score": 0.87
    }
  ],
  "retrievedDocumentCount": 1
}
```

Send just `{"question":"Who approves large withdrawals?"}` to `/api/v1/ai/rag/advisor/default` to see the dedicated client's fixed settings. To search only a particular upload, call `/filter` as follows.

```bash
curl -sS http://127.0.0.1:8090/api/v1/ai/rag/advisor/filter \
  -H 'Content-Type: application/json' \
  -d '{"question":"Who can release a settlement hold after reconciliation?","sourceId":"fiat-settlement-rules","topK":3,"similarityThreshold":0}'
```

Look for `sourceId: fiat-settlement-rules` on all hits and the hold policy on page 2. Try `"category": "operations"` on its own and then alongside `sourceId`. For a cross-language comparison, ask “پس از تطبیق حساب‌ها چه کسی می‌تواند تعلیق تسویه را رفع کند؟” and check which English chunks match and whether the answer is in Persian.

## Advantages and limitations

| Aspect | Lesson 10 manual RAG | Lesson 11 advisor RAG |
| --- | --- | --- |
| Pipeline | Service calls the store and builds the prompt explicitly | The advisor retrieves and augments within the ChatClient chain |
| Prompt and references | Bounded excerpts, metadata, and application-assigned references such as `[S1]` | Built-in template joins retrieved text. IDs, scores, and metadata are available in the response context |
| Inspectability | Retrieval and prompt preview endpoints, with separate stage timings on ask | Full call with advisor context and total latency. Debug inside the chain to see the prompt |
| Zero hits | Fixed response without generation | The model receives an empty-context prompt |

The advisor moves retrieval and prompt assembly out of endpoint code while keeping the original hits available for inspection. Its template uses the full text of the returned chunks. `topK` bounds their count, and ingestion chunk size and document text determine how large the prompt becomes. Prompt instructions can reduce the influence of misleading document text, but the model can still produce unsupported answers. Similarity scores measure embedding matches.

## IntelliJ breakpoints

1. Break in `RagAdvisorService.requestWithAdvisor` to inspect the requested search settings. For the default route, break in `RagAdvisorConfig.ragAdvisorChatClient` during startup and in `askWithDefaultAdvisor` during the call.
2. Attach the 2.1.0 source jar for `spring-ai-vector-store-advisor`. Break in `QuestionAnswerAdvisor.before` and inspect the original user message, request context, and `SearchRequest` sent to the vector store.
3. Break after the template renders in `before` and inspect the augmented user message. Run an empty retrieval to see the next advisor still invoke the model.
4. Break in `QuestionAnswerAdvisor.after` and `RagAdvisorService.retrievedDocuments` to follow the same retrieved list into the HTTP response.
5. Run `./mvnw -Dtest=RagAdvisorEndpointsTests test` to step through the real advisor with an in-memory recording store, deterministic embeddings, and a recording chat model.
