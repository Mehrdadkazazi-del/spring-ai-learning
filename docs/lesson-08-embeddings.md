# Lesson 08 · Embeddings, vector stores and semantic search

`EmbeddingModel` converts text into a vector of floating-point values. `ChatModel` generates a response from messages. This lesson returns vectors and retrieved documents directly.

A vector's **dimensions** are the number of values it contains. Two vectors need the same dimensions and must come from the same embedding space for a meaningful comparison. **Cosine similarity** is their dot product divided by the product of their lengths. It ranges from −1 (opposite) through 0 (orthogonal) to 1 (same direction). A zero vector has no direction. The API rejects zero vectors and incompatible dimensions with HTTP 502. Cosine similarity is neither a probability nor a measure of factual correctness.

A Spring AI `Document` holds a stable ID, text and metadata. During **indexing**, `VectorStore.add` embeds the text and stores the vector alongside the document. During **retrieval**, `VectorStore.similaritySearch` embeds the query with the same model and ranks stored vectors by cosine similarity. This lesson stores category and source as metadata and embeds the document text alone.

## Run with a real provider

Choose an OpenAI-compatible provider that offers an embeddings endpoint. Use its documented API prefix, often ending in `/v1`, and a model that accepts the `dimensions` request parameter. Set a dimension count the model supports. Check whether the model supports English and Persian for the exercises below.

```bash
export EMBEDDING_BASE_URL='https://embedding-provider.example/v1'
export EMBEDDING_MODEL='replace-with-your-embedding-model-id'
export EMBEDDING_DIMENSIONS=1536
read -rsp 'Embedding provider API key: ' EMBEDDING_API_KEY
echo
export EMBEDDING_API_KEY
./mvnw spring-boot:run -Dspring-boot.run.profiles=embedding
```

The dedicated client is built in `EmbeddingConfig` from the following Spring AI 2.1.0 properties, verified against the resolved `OpenAiEmbeddingProperties` and its inherited connection properties. The existing chat settings continue to use `LLM_*`. The `embedding` profile can be used on its own or alongside the previous lesson profiles.

| Environment variable | Spring AI property |
| --- | --- |
| `EMBEDDING_BASE_URL` | `spring.ai.openai.embedding.base-url` |
| `EMBEDDING_API_KEY` | `spring.ai.openai.embedding.api-key` |
| `EMBEDDING_MODEL` | `spring.ai.openai.embedding.model` |
| `EMBEDDING_DIMENSIONS` | `spring.ai.openai.embedding.dimensions` |

Run **Embed a sentence** from the Postman folder first, or make the request below. Check that `vector.length` matches `dimensions` and that the returned model is the expected one. The API uses the provider's model name when supplied and falls back to the configured name. Provider errors surface as HTTP errors.

```bash
curl -sS http://127.0.0.1:8090/api/v1/ai/embedding/embed \
  -H 'Content-Type: application/json' \
  -d '{"text":"Withdrawal requests require financial approval."}'
```

## Index and search the fictional dataset

In **Lesson 08 — Embeddings and Semantic Search** in Postman, run **Index six fictional Fiat documents**. The request contains withdrawal, deposit, and special settlement examples in English and direct debit, recurring payments, and accounting examples in Persian. Every business rule is fictional.

1. Look for the literal phrase `cash out` in the index request body. It is absent. Run **Semantic search in English** to see whether the differently worded query retrieves `withdrawal-en`.
2. Look for the literal word `آبونمان` in the same request body. It is absent. Run **Semantic search in Persian** to see whether the query retrieves `recurring-fa`.
3. Try `topK: 1` or raise `similarityThreshold`. Top K caps the number of hits. The threshold filters by similarity. A query can return fewer hits or an empty list. Lower the threshold if you want to inspect weaker candidates. Ranking and cross-language similarity depend on the provider's model.

All routes are POST under `/api/v1/ai/embedding` and use JSON. The routes are available with the `embedding` profile.

| Route | Input | Output |
| --- | --- | --- |
| `/embed` | `text` | `model`, `dimensions`, `vector` |
| `/compare` | `text1`, `text2` | `dimensions`, `cosineSimilarity` |
| `/documents` | `documents`, each with `id`, `text` and `metadata` containing `category` and `source` | Indexed `ids` |
| `/search` | `query`, `topK` (1–10), `similarityThreshold` (0–1) | Array of hits with `id`, `text`, `metadata` and `score` |

Text and queries allow up to 2,000 characters. Each indexing request accepts 1–10 documents. Use a stable ID of up to 64 ASCII letters, digits, underscores or hyphens, starting with a letter or digit. Category and source allow up to 80 and 120 characters. IDs must be unique within a request. Both stores replace a document when its ID is reused in a later request. If an in-memory batch fails after some documents were indexed, retrying the same IDs updates those entries.

## Store the vectors in PostgreSQL

`SimpleVectorStore` scans its in-memory documents, which are cleared on application restart. `PgVectorStore` persists them with PostgreSQL and pgvector. The lesson configures exact cosine search for this small dataset. Cosine distance is `1 - cosine similarity`, so smaller distances rank higher. In the resolved Spring AI 2.1.0 implementation, `SimpleVectorStore` includes scores equal to the threshold, while `PgVectorStore` applies a strict cosine-distance cutoff that excludes exact equality. The pgvector metadata can also include the computed distance. [Spring AI PgVectorStore reference](https://docs.spring.io/spring-ai/reference/integrations/vector-stores/pgvector.html)

Set `VECTOR_DB_USER` and `VECTOR_DB_PASSWORD` in the shell or use the entries from `.env.example` in a local `.env` and export them for Maven. Docker Compose reads `.env` automatically. Use a separate Compose project so the Lesson 07 session database remains independently managed. [Pinned pgvector image](https://hub.docker.com/layers/pgvector/pgvector/0.8.1-pg17/images/sha256-e117f7e160d2bac88ced018d073944214a558c54e3ebf725fe7f33e232ea05f0?tab=layers)

```bash
docker compose -p spring-ai-vectors -f compose.vector.yaml up -d --wait pgvector
./mvnw spring-boot:run -Dspring-boot.run.profiles=embedding,vector-postgres
```

`VECTOR_DB_URL` defaults to `jdbc:postgresql://127.0.0.1:5434/spring_ai_vectors`. Spring AI initializes the extension and table at startup for local development. Tables have an explicit `vector(n)` column. The provider URL, model ID, and dimensions determine the table name, so changing any of those selects a separate table and requires indexing the documents again. Use a versioned model ID where available. If your provider changes the model behind an existing alias, select a new versioned ID or use a new database and reindex.

After indexing, connect with psql and inspect the table. Use the table shown in the Spring startup log if more than one table exists.

```bash
docker compose -p spring-ai-vectors -f compose.vector.yaml exec pgvector \
  psql -U "$VECTOR_DB_USER" -d spring_ai_vectors
```

```sql
\dt public.lesson08_*
-- Substitute the actual lesson08_ table name for YOUR_TABLE.
\d public.YOUR_TABLE
SELECT id, metadata, vector_dims(embedding) AS dimensions,
       left(embedding::text, 100) AS vector_preview
FROM public.YOUR_TABLE
ORDER BY id;
```

## Test and debug

`./mvnw clean test` runs the ordinary suite without Docker, a database, or provider credentials. The embedding tests use deterministic provider responses to verify vector handling, math, validation and retrieval. Use the real-provider exercise to assess semantic quality.

With pgvector running and `VECTOR_DB_*` available to Maven, run the optional database test below. It uses real pgvector storage and canned embedding responses.

```bash
./mvnw -Dpostgres.vector.tests=true -Dtest=PostgresVectorTests test
```

1. Read `EmbeddingController` first. Break at `compare` or `search` and inspect the validated request.
2. Step into `EmbeddingService`. Inspect the dot product and squared norms during comparison, or the `SearchRequest` during retrieval.
3. Break in `EmbeddingConfig.CheckedEmbeddingModel.call` to inspect the provider's vectors before the operation uses them. Compare their lengths with the configured dimension.
4. Break in Spring AI's `SimpleVectorStore.doSimilaritySearch` or `PgVectorStore.doSimilaritySearch` and inspect the returned documents and scores. Attach the resolved 2.1.0 sources in IntelliJ to step into the implementation.
