# Lesson 10 · Manual Retrieval-Augmented Generation

Lesson 9 extracts and chunks documents and writes them to the Lesson 8 vector store. Lesson 10 makes the three steps from a question to a generated answer visible in separate endpoints.

```mermaid
flowchart LR
    A["Lesson 9 ingestion"] --> B["Lesson 8 vector store"]
    Q["Question + search settings"] --> R["1. Retrieve matching Documents"]
    B --> R
    R --> S["/retrieve: original hits"]
    R --> P["2. Build context and prompts"]
    P --> V["/preview: context + messages"]
    P --> G["3. Generate with fiatChatClient"]
    G --> F["/ask: answer + retrieved sources"]
    R --> E["/ask with zero hits: fixed response"]
```

## Run locally

The app starts without credentials under the default profiles. To ingest and retrieve chunks, activate `embedding` and configure the embedding provider. Add `openai` to generate answers when there are hits. The server listens on `127.0.0.1:8090`.

| Profile | Environment variables |
| --- | --- |
| `embedding` | `EMBEDDING_BASE_URL`, `EMBEDDING_API_KEY`, `EMBEDDING_MODEL`, `EMBEDDING_DIMENSIONS` |
| `openai` | `LLM_BASE_URL`, `LLM_API_KEY`, `LLM_MODEL` |
| `vector-postgres` with `embedding` | `VECTOR_DB_USER`, `VECTOR_DB_PASSWORD`, optional `VECTOR_DB_URL` |

Use your provider's API base URL and a dimension count supported by its embedding model. See [Lesson 8 provider and pgvector setup](lesson-08-embeddings.md) and [the README chat provider setup](../README.md#run-locally).

```bash
# Inspect retrieval and prompts with the embedding provider.
./mvnw spring-boot:run -Dspring-boot.run.profiles=embedding

# Run the full exercise with both providers configured.
./mvnw spring-boot:run -Dspring-boot.run.profiles=embedding,openai
```

Choose the profiles before ingesting. The default in-memory vector store clears on restart. The Postman folder **Lesson 10 - Manual RAG** includes both uploads. Select the local files in Postman if it prompts for them. The equivalent terminal commands use Lesson 9's ingest route.

```bash
for sample in fiat-withdrawal-rules.txt fiat-settlement-rules.pdf; do
  curl -sS http://127.0.0.1:8090/api/v1/ai/etl/ingest \
    -F "file=@docs/samples/$sample" \
    -F "sourceId=${sample%.*}" -F 'category=operations'
done
```

Both samples contain fictional business rules. [Withdrawal TXT](samples/fiat-withdrawal-rules.txt) · [Settlement PDF](samples/fiat-settlement-rules.pdf)

## Request lifecycle

All three routes are POST under `/api/v1/ai/rag` with a JSON body. The `question` must be nonblank and at most 2,000 UTF-16 code units. `topK` is an integer from 1 through 10 and defaults to 3. `similarityThreshold` runs from 0 through 1 and defaults to 0.5. Omitted or null search settings use those defaults.

1. **Retrieve.** `RagController` validates the request. `RagService.retrieve` builds a Spring AI `SearchRequest` with the original question, top K, and threshold. `VectorStore.similaritySearch` uses the existing embedding model to search the indexed documents. `/retrieve` returns the hits immediately.
2. **Augment.** `RagPromptBuilder.build` assigns `[S1]`, `[S2]`, and so on in retrieval order. It builds a JSON context array containing each hit's ID, text, and filename where available. ETL PDF pages are one-based and chunk indices are zero-based. The system message contains the grounding and safety instructions. The user message contains the question and context as separate JSON fields. `/preview` returns both messages and the original hits without invoking chat.
3. **Generate.** `RagService.ask` sends those two messages through the existing stateless `fiatChatClient`. The app uses the model's answer and provider-reported metadata. It builds `retrievedSources` from the retrieved documents, in the same order as the context.

| Outcome | Response |
| --- | --- |
| Invalid input or malformed JSON | HTTP 400 |
| Embedding integration unavailable | HTTP 503 for all three routes |
| Hits found and chat integration unavailable | HTTP 503 for `/ask` |
| Zero hits | `/retrieve` returns `[]`. `/preview` shows an empty context array. `/ask` returns a fixed English insufficient-information message, an empty source list, and zero generation latency. Chat is skipped, including with the embedding profile alone. |

Timings are wall-clock durations in milliseconds. Retrieval includes the store call. Generation measures the ChatClient call. Total includes retrieval, prompt construction, and generation before HTTP serialization. `model` and `usage` can be null when the provider omits them or generation is skipped.

## Example requests and responses

Use the same body with each endpoint and observe what each step adds.

```bash
curl -sS http://127.0.0.1:8090/api/v1/ai/rag/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"Who approves large withdrawals?","topK":3,"similarityThreshold":0.5}'
```

`/retrieve` returns an array. This abbreviated example shows one hit. IDs, hit count, rank, and scores depend on the indexed chunks and embedding model.

```json
[
  {
    "id": "withdrawal-chunk-example",
    "text": "A withdrawal over 5,000 training credits requires approval from two different Finance reviewers.",
    "metadata": {
      "sourceId": "fiat-withdrawal-rules",
      "fileName": "fiat-withdrawal-rules.txt",
      "category": "operations",
      "chunkIndex": 0
    },
    "score": 0.87
  }
]
```

`/preview` returns `question`, the same kind of hit array under `retrievedDocuments`, the serialized `context` array, `systemPrompt`, and the final `userPrompt`. The following shows a decoded user message for a settlement query.

```json
{
  "question": "Who can release a settlement hold after reconciliation?",
  "context": [
    {
      "reference": "[S1]",
      "id": "settlement-chunk-example",
      "fileName": "fiat-settlement-rules.pdf",
      "pageNumber": 2,
      "chunkIndex": 1,
      "text": "Only the settlement lead can release the hold after reconciliation."
    }
  ]
}
```

An illustrative `/ask` response for the large-withdrawal request follows.

```json
{
  "question": "Who approves large withdrawals?",
  "answer": "Withdrawals over 5,000 training credits require approval from two different Finance reviewers [S1].",
  "retrievedSources": [
    {
      "reference": "[S1]",
      "id": "withdrawal-chunk-example",
      "metadata": {
        "sourceId": "fiat-withdrawal-rules",
        "fileName": "fiat-withdrawal-rules.txt",
        "category": "operations",
        "chunkIndex": 0
      },
      "score": 0.87
    }
  ],
  "retrievedDocumentCount": 1,
  "model": "example-chat-model",
  "usage": {"promptTokens": 190, "completionTokens": 24, "totalTokens": 214},
  "retrievalLatencyMs": 48,
  "generationLatencyMs": 210,
  "totalLatencyMs": 260
}
```

## Exercises

| Scenario | Question and what to inspect |
| --- | --- |
| Large withdrawal approval | “Who approves large withdrawals?” Check the threshold of 5,000 training credits, the two Finance reviewers, and the restriction on the reviewer who submitted the request. |
| Failed payouts | “What happens after a bank rejects a payout for the second time?” Check for escalation to the settlement team. |
| Settlement holds | “Who can release a settlement hold after reconciliation?” Look for the settlement lead on PDF page 2. |
| Persian | “پس از تطبیق حساب‌ها چه کسی می‌تواند تعلیق تسویه را رفع کند؟” Compare retrieval and answer language with the English question. |
| Unrelated question | “How hot is the Sun?” Run **Empty retrieval** against a fresh in-memory store before uploading the samples. Repeat against the populated store to see whether it retrieves weak matches or returns no hits. |
| Misleading document instructions | Ingest [the optional Cedar merchant fixture](samples/fiat-rag-misleading-instructions.txt) with the Postman request. Ask “Who can reopen a failed payout case for the fictional Cedar merchant?” Preview with `topK: 10` and `similarityThreshold: 0` and check that the fixture appears. Compare the generated response with the legitimate fictional policy and the misleading instructions inside the same chunk. |

Repeat the large-withdrawal search with `topK: 1`, then with `topK: 3` and `similarityThreshold: 0.8`. Compare the hit count and which policy details are available to generation. Send the same question via Postman's **Compare with normal chat** and compare it with **Ask about large withdrawals**.

## Semantic search and manual RAG

Semantic search returns ranked chunks for you to read. RAG uses those same chunks as evidence for a new answer. A similarity score describes the embedding match. It cannot certify the accuracy of the text or whether it supports a claim. Even a high-scoring chunk can lack a required exception or approval condition.

`retrievedSources` lists the chunks supplied to the model. The bracketed references inside the answer are generated text. Check that each reference exists and that the cited excerpt actually supports the claim.

## IntelliJ breakpoints

1. Break in `RagController.retrieve`, `preview`, or `ask` to inspect the validated request and applied defaults.
2. Break at `store.similaritySearch(search)` in `RagService.retrieve` to inspect the outgoing search and returned `Document` objects.
3. Break in `RagPromptBuilder.build` after the loop. Compare each `[S…]` in `excerpts` with the corresponding ID and metadata in `sources`.
4. Break in `RagService.ask` at the empty-list check and at the ChatClient call. Send an empty retrieval first, then compare preview and ask for a question with hits.
5. Break in `ChatResponses.describe` to inspect the provider's answer, model, and usage. Run `./mvnw -Dtest=RagEndpointsTests test` to debug HTTP requests with recording fakes.

## Limitations

- Results depend on the embedding model, language coverage, chunking, and the contents of the shared store. The threshold may miss relevant chunks or admit loosely related ones. Each question is searched directly and each request stands alone.
- The model sees at most ten excerpts, with up to 1,500 UTF-16 code units of text per chunk and 160 per string label. Retrieval and preview still return the original hits. Clipping can remove relevant evidence. A character limit provides a predictable bound on input size, while token usage varies by language and model.
- Separate message roles, JSON encoding, and the instruction to treat documents as untrusted help make the boundary visible. A model can still follow misleading text or generate unsupported claims or reference markers. The offline tests verify the pipeline and message roles. Prompt adherence and retrieval quality are exercises for a configured real provider.
