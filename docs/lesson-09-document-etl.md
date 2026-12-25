# Lesson 09 · Document processing, chunking, and ETL

ETL stands for extract, transform, and load. A Spring AI `Document` carries a chunk's ID, text, and metadata. Start at `DocumentEtlController` and follow both routes into `DocumentEtlService.prepareChunks`. [Spring AI ETL reference](https://docs.spring.io/spring-ai/reference/rag/etl/index.html)

1. **Extract.** Wrap the uploaded bytes as a Spring resource. `TextReader` produces one document from a UTF-8 TXT file. `PagePdfDocumentReader` produces one document per PDF page with extractable text. [Text reader reference](https://docs.spring.io/spring-ai/reference/integrations/document-readers/json-text.html) · [PDF reader reference](https://docs.spring.io/spring-ai/reference/integrations/document-readers/pdf.html)
2. **Transform.** `TokenTextSplitter` splits each document independently. PDF chunks stay within one page. The default target is 256 tokens with zero overlap. Set `fiat.etl.chunk-size` to an integer from 1 through 1024. Lower the target to see more chunks from the samples. [Spring AI transformer reference](https://docs.spring.io/spring-ai/reference/rag/etl/transformers.html)
3. **Load.** Ingestion submits the chunks to Lesson 8's `VectorStore.add`. The store uses the existing embedding model and holds the text, vectors, and metadata together. [Lesson 8 guide](lesson-08-embeddings.md)

Each chunk contains `id`, `text`, and `metadata`. The metadata includes reader fields such as TXT `charset` and `source`, or PDF `file_name` and the one-based `page_number`. The lesson adds `sourceId`, `fileName`, `category`, and a zero-based `chunkIndex` across the entire upload.

## Try preview locally

From the repository root, start the app with its default profiles and a smaller chunk target for the exercise.

```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments=--fiat.etl.chunk-size=64
```

Open **Lesson 09 — Document Processing, Chunking, and ETL** in the [Postman collection](../postman/spring-ai-learning.postman_collection.json). Select the local file in the multipart `file` field if Postman asks for it. Both samples describe fictional rules. [Withdrawal TXT](samples/fiat-withdrawal-rules.txt) · [Two-page settlement PDF](samples/fiat-settlement-rules.pdf)

```bash
curl -sS http://127.0.0.1:8090/api/v1/ai/etl/preview \
  -F 'file=@docs/samples/fiat-withdrawal-rules.txt' \
  -F 'sourceId=fiat-withdrawal-rules' \
  -F 'category=operations'
```

The response contains a `chunks` array. The preview runs without embedding credentials and completes before the load stage. Try the PDF preview and check `metadata.page_number` on each chunk.

## Ingest and search

Configure your embedding provider as in [Lesson 8](lesson-08-embeddings.md). Stop the preview instance and start with `embedding` for the in-memory store or `embedding,vector-postgres` for persistent pgvector storage. Keep the same chunk target to reproduce the preview IDs.

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=embedding \
  -Dspring-boot.run.arguments=--fiat.etl.chunk-size=64
```

```bash
curl -sS http://127.0.0.1:8090/api/v1/ai/etl/ingest \
  -F 'file=@docs/samples/fiat-settlement-rules.pdf' \
  -F 'sourceId=fiat-settlement-rules' \
  -F 'category=operations'
```

Ingestion returns `{"ingestedChunks": N}`, where `N` is the count submitted successfully. Search the same running store through Lesson 8.

```bash
curl -sS http://127.0.0.1:8090/api/v1/ai/embedding/search \
  -H 'Content-Type: application/json' \
  -d '{"query":"Who can release a settlement hold after reconciliation?","topK":5,"similarityThreshold":0}'
```

Look for hits with `metadata.sourceId` equal to `fiat-settlement-rules` and `metadata.page_number` equal to `2`. Compare the returned IDs with the PDF preview. The search ranks all indexed documents in the active store, so the results depend on the embedding model and the other documents you've ingested.

## Limits and repeat uploads

Both routes use multipart form data and require `file`, a nonblank `sourceId` of up to 120 characters, and a nonblank `category` of up to 80 characters. Filenames are labels for metadata. The reader only receives bytes from the upload.

| HTTP status | Cause |
| --- | --- |
| 400 | Missing or invalid fields, empty or unreadable file, invalid UTF-8, unreadable PDF, or a file without extractable text |
| 413 | File over 2 MiB (2,097,152 bytes) or multipart request over 3 MiB including form overhead |
| 415 | File extension other than `.txt` or `.pdf`, or request media type other than multipart form data |
| 422 | More than 100 PDF pages, 2,097,152 extracted characters, or 100 generated chunks |
| 503 | Ingestion has no available vector store, or the database connection fails during storage |

IDs are derived from the upload bytes, filename, `sourceId`, chunk target, and chunk position. Re-uploading the same file with the same filename, `sourceId`, and chunk target writes the same IDs in both stores and refreshes the metadata. The count includes refreshed chunks. A change to the bytes or chunk target creates a new set of IDs. Both revisions stay searchable until the old IDs are deleted from the store or the in-memory app restarts.

Run the suite with `./mvnw test`. The Lesson 9 tests exercise the readers and HTTP endpoints with local fixtures and a recording test vector store. They also check the route behavior when the app has no vector store.
