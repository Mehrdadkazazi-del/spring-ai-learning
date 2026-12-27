# Lesson 12 · Advanced RAG

`RetrievalAugmentationAdvisor` assembles a RAG pipeline from interchangeable components. Lesson 12 uses the Spring AI 2.1.0 advisor and the same vector store, embedding model, and stateless chat client used in Lessons 8–11. The diagnostic routes let you inspect individual stages, and `/ask` lets Spring AI run the complete pipeline.

## Run locally

The default application starts without credentials. Activate the existing profiles for the integrations you plan to use.

| Routes | Profiles and configuration |
| --- | --- |
| `/rewrite`, `/expand` | `openai` with `LLM_BASE_URL`, `LLM_API_KEY`, and `LLM_MODEL` |
| `/rerank` | `embedding` with `EMBEDDING_BASE_URL`, `EMBEDDING_API_KEY`, `EMBEDDING_MODEL`, and `EMBEDDING_DIMENSIONS` |
| `/basic`, `/retrieve`, `/ask` | Both profiles. `/retrieve` uses chat for expansion. |

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=embedding,openai
```

Add the existing `vector-postgres` profile and configure its database to persist vectors. A valid request requiring an inactive integration returns HTTP 503. Invalid request bodies return HTTP 400. See [Lesson 8 for embedding and pgvector setup](lesson-08-embeddings.md) and [the README for chat provider setup](../README.md#run-locally).

Open **Lesson 12 - Advanced RAG** in the [Postman collection](../postman/spring-ai-learning.postman_collection.json). Try the two empty-context requests on a fresh in-memory store. Then use the folder's ingest requests to load the fictional [withdrawal rules](samples/fiat-withdrawal-rules.txt) and [settlement rules](samples/fiat-settlement-rules.pdf) through Lesson 9. In Postman, select the local files if prompted.

## Components and request lifecycle

```mermaid
sequenceDiagram
    participant H as AdvancedRagService
    participant C as ChatClient
    participant A as RetrievalAugmentationAdvisor
    participant Q as Rewrite and Expansion
    participant V as VectorStoreDocumentRetriever
    participant J as Joiner and Post-processors
    participant U as ContextualQueryAugmenter
    participant M as ChatModel
    H->>C: Original question and request-level advisor
    C->>A: Run before the final chat call
    opt Rewrite enabled
        A->>Q: Rewrite query
        Q->>M: Generate one search query using a plain client
        M-->>Q: Rewritten query
        Q-->>A: Search query
    end
    opt Expansion enabled
        A->>Q: Expand the current search query
        Q->>M: Generate search variants using a plain client
        M-->>Q: Variant lines
        Q-->>A: Effective queries
    end
    loop Each effective query
        A->>V: Search the shared vector store
        V-->>A: Scored documents
    end
    A->>J: Join by document ID, optionally rerank, limit finalTopK
    J-->>A: Final documents
    A->>U: Original question and final documents
    U-->>A: Augmented user message
    A-->>C: Augmented request and document context
    C->>M: Generate the final answer
    M-->>C: Answer and provider metadata
    C-->>H: Answer and final advisor documents
```

1. **Rewrite.** `RewriteQueryTransformer` produces one concise search query from informal wording. Its prompt asks the model to preserve the language, business meaning, numbers, units, and constraints, and to leave unresolved references ambiguous. “What happens if the bank rejects it?” lacks the entity that “it” refers to. Try it alongside “What happens if the bank rejects a payout for the second time?” and check that the model keeps the second-rejection condition where supplied. Rewrite quality depends on the provider. A blank or oversized rewrite falls back to the input.
2. **Expand.** `MultiQueryExpander` requests `numberOfQueries` new variants and includes the input query first. With rewrite enabled, that input is the rewritten query. A request for 3 variants therefore produces **up to 4 effective queries**. The official component falls back to just its input when the model does not return the expected line count. Blank variants can be dropped, and the lesson removes duplicate query texts after trimming for comparison and drops variants over 2,000 UTF-16 code units. The input query remains available for retrieval.
3. **Retrieve and join.** `VectorStoreDocumentRetriever` sends one search per effective query. The shared store computes embeddings and applies the per-query top K and similarity threshold. `ConcatenationDocumentJoiner` keeps the first encountered copy of each document ID and sorts by descending similarity, treating a missing score as zero for ordering. The advisor groups results in a map whose iteration order is unspecified. If the same document ID has different scores across queries, the retained score depends on the joiner's encounter order. `/retrieve` joins in effective-query order and reports the total raw hits minus the unique document count as `duplicateCount`.
4. **Post-process.** When enabled, the educational reranker scores the joined documents against the original question. `/ask` then applies `finalTopK` even with reranking disabled. `/basic` uses the real advisor with the retriever and augmenter, the advisor's default joiner, and the search limit.
5. **Augment and generate.** `ContextualQueryAugmenter` combines the original question with the final excerpts. Each excerpt is clipped to 1,500 UTF-16 code units and JSON-encoded. The system message instructs the model to answer in the question's language using the evidence and to treat document text as untrusted. JSON and role separation provide a clear prompt boundary, and a model can still produce unsupported answers. The HTTP response contains the original documents with their text, metadata, and scores from the advisor's call context.

### Reranking formula

The post-processor computes `0.7 × lexical coverage + 0.3 × similarity`. Coverage is the fraction of unique question tokens found in the document. Tokenization uses Unicode letters, combining marks, and numbers after NFKC normalization, case folding to lowercase, and normalization of Arabic Yeh and Kaf to the Persian forms. A query with zero tokens has zero coverage. Similarity is clamped to [0, 1] for the formula, with absent or non-finite scores treated as zero. Equal reranking scores preserve input order.

This is a teaching heuristic. A trained cross-encoder evaluates the query and document jointly and can account for meaning beyond literal token overlap. This lesson's formula can reward common words and misses synonyms, inflections, and translations. The original document score and metadata remain intact. `/rerank` exposes the before and after ordering and the separate `rerankingScore` per result.

### Empty context

On Spring AI 2.1.0 the advisor still invokes the final chat model in both modes. Use a fresh store for a guaranteed empty search.

| `allowEmptyContext` | User message sent by the augmenter when there are zero hits | Final model invocation |
| --- | --- | --- |
| `false` (default) | The lesson's empty-context instruction to report insufficient evidence, with the original question for language and context | Yes |
| `true` | The unchanged original user question | Yes |

The lesson applies its grounding system message in both cases. Both responses have zero retrieved documents. Compare with Lesson 10, which explicitly short-circuits generation when retrieval returns no hits.

## Requests and responses

All endpoints are JSON POSTs under `/api/v1/ai/rag/advanced`. Questions must be nonblank and at most 2,000 UTF-16 code units. `topK` and `finalTopK` are integers from 1 through 10 and default to 3. `similarityThreshold` runs from 0 to 1 and defaults to 0.5. `numberOfQueries` is an integer from 1 through 5 and defaults to 3 new variants. The three stage flags default to false and are independent. Omitted or null numeric settings use their defaults.

| Route | Request fields after `question` | Inspect |
| --- | --- | --- |
| `/basic` | `topK`, `similarityThreshold`, `allowEmptyContext` | Answer and the documents returned by basic modular RAG |
| `/rewrite` | None | `originalQuestion`, `rewrittenQuestion`, `latencyMs` |
| `/expand` | `numberOfQueries` | `originalQuestion`, `expandedQueries` (including input), `latencyMs` |
| `/retrieve` | `topK`, `similarityThreshold`, `numberOfQueries` | Effective queries, hits per query, combined documents, duplicate count, and search latency |
| `/rerank` | `topK`, `similarityThreshold` | One direct search and the ordered results before and after lexical reranking |
| `/ask` | `topK`, `similarityThreshold`, `enableRewrite`, `enableExpansion`, `enableReranking`, `numberOfQueries`, `finalTopK`, `allowEmptyContext` | Answer and the actual final documents in the advisor context |

```bash
base=http://127.0.0.1:8090/api/v1/ai/rag/advanced
curl -sS "$base/rewrite" -H 'Content-Type: application/json' \
  -d '{"question":"What happens if the bank rejects it?"}'
curl -sS "$base/expand" -H 'Content-Type: application/json' \
  -d '{"question":"Who approves large withdrawals?","numberOfQueries":3}'
curl -sS "$base/retrieve" -H 'Content-Type: application/json' \
  -d '{"question":"Who approves large withdrawals?","numberOfQueries":3,"topK":5,"similarityThreshold":0.5}'
curl -sS "$base/rerank" -H 'Content-Type: application/json' \
  -d '{"question":"Who can release a settlement hold after reconciliation?","topK":5}'
curl -sS "$base/basic" -H 'Content-Type: application/json' \
  -d '{"question":"اگه بانک بار دوم پرداخت رو رد کنه چی می‌شه؟","topK":3,"allowEmptyContext":false}'
curl -sS "$base/ask" -H 'Content-Type: application/json' \
  -d '{"question":"Who approves large withdrawals?","topK":5,"similarityThreshold":0.5,"enableRewrite":true,"enableExpansion":true,"enableReranking":true,"numberOfQueries":3,"finalTopK":3}'
```

For a controlled comparison, send the same `{"question":"Who approves large withdrawals?","topK":3,"similarityThreshold":0.5}` body to `/api/v1/ai/rag/ask`, `/api/v1/ai/rag/advisor/ask`, and `/api/v1/ai/rag/advanced/ask`. All optional Lesson 12 stages are disabled in this comparison. The first runs manual RAG, the second uses `QuestionAnswerAdvisor`, and the third uses `RetrievalAugmentationAdvisor`.

## Model calls, costs, and latency

- `/basic` uses one vector search and one chat call. `/rewrite` and `/expand` each use one chat call. `/retrieve` uses one chat call for expansion and one vector search per effective query. `/rerank` uses one vector search and local CPU work.
- `/ask` invokes the chat model once to generate the final answer, plus one call each for enabled rewriting and expansion. This counts logical calls. Provider retries may add upstream requests. Expanding can improve coverage but increases embedding requests and store work. This lesson executes searches sequentially on the request thread, so search durations accumulate. The final document cap reduces prompt size. Lowering it can omit useful evidence.
- `/basic` and `/ask` report the returned model ID and token usage when provided. The usage is for final generation. `totalLatencyMs` covers the pipeline through final generation. Standalone `retrievalLatencyMs` measures search work apart from expansion and joining, and `rerankingLatencyMs` measures the local scoring and sorting. The service reads final documents from the advisor context on the same execution. Standalone endpoints provide the per-stage diagnostics.

## IntelliJ breakpoints

1. Break in `AdvancedRagController.ask` to see the validated options, then in `AdvancedRagService.ask` to inspect the advisor's configured stages.
2. Open the `spring-ai-rag` 2.1.0 sources. Break in `RetrievalAugmentationAdvisor.before`, `RewriteQueryTransformer.transform`, and `MultiQueryExpander.expand`. Follow the original and transformed queries and the expansion result.
3. Break in `VectorStoreDocumentRetriever.retrieve` to check the search request. Break in `ConcatenationDocumentJoiner.join` and `EducationalRerankingPostProcessor.rank` to inspect IDs, duplicates, similarity, and reranking scores.
4. Break in `ContextualQueryAugmenter.augmentQueryWhenEmptyContext` and then step to the model call. Run both empty-context Postman requests and compare the user messages.
5. Break in `AdvancedRagService.generate` after the advisor returns. Inspect `RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT` and the provider response metadata. Run `./mvnw -Dtest=AdvancedRagEndpointsTests test` to step through the real components with a recording model and fake vector store.
