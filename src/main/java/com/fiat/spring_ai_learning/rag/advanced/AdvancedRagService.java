package com.fiat.spring_ai_learning.rag.advanced;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.Answer;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.AskRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.BasicRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.ExpandRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.ExpansionResult;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.QueryDocuments;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RankedDocument;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RerankRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RerankingResult;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RetrievalResult;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RetrieveRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RetrievedDocument;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RewriteResult;
import com.fiat.spring_ai_learning.service.ChatResponses;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.rag.Query;
import org.springframework.ai.rag.advisor.RetrievalAugmentationAdvisor;
import org.springframework.ai.rag.postretrieval.document.DocumentPostProcessor;
import org.springframework.ai.rag.retrieval.join.ConcatenationDocumentJoiner;
import org.springframework.ai.rag.retrieval.search.DocumentRetriever;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.SyncTaskExecutor;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Service
class AdvancedRagService {

    private final ObjectProvider<VectorStore> vectorStore;
    private final ObjectProvider<ChatClient> chatClient;
    private final ObjectMapper json;
    private final ConcatenationDocumentJoiner joiner = new ConcatenationDocumentJoiner();
    private final EducationalRerankingPostProcessor reranker = new EducationalRerankingPostProcessor();

    AdvancedRagService(ObjectProvider<VectorStore> vectorStore,
            @Qualifier("fiatChatClient") ObjectProvider<ChatClient> chatClient, ObjectMapper json) {
        this.vectorStore = vectorStore;
        this.chatClient = chatClient;
        this.json = json;
    }

    Answer basic(BasicRequest request) {
        long start = System.nanoTime();
        var advisor = advisor(request.question(), request.topK(), request.similarityThreshold(),
                Boolean.TRUE.equals(request.allowEmptyContext())).build();
        return generate(request.question(), requireChatClient(), advisor, start);
    }

    RewriteResult rewrite(String question) {
        long start = System.nanoTime();
        var rewritten = AdvancedRagConfig.rewriter(requireChatClient()).transform(new Query(question));
        return new RewriteResult(question, rewritten.text(), elapsedMs(start));
    }

    ExpansionResult expand(ExpandRequest request) {
        long start = System.nanoTime();
        var queries = expand(request.question(), request.numberOfQueries());
        return new ExpansionResult(request.question(), queryTexts(queries), elapsedMs(start));
    }

    RetrievalResult retrieve(RetrieveRequest request) {
        var retriever = retriever(request.topK(), request.similarityThreshold());
        var queries = expand(request.question(), request.numberOfQueries());
        var hits = new LinkedHashMap<Query, List<List<Document>>>();
        long start = System.nanoTime();
        for (Query query : queries) {
            hits.put(query, List.of(retriever.retrieve(query)));
        }
        long retrievalLatency = elapsedMs(start);

        var combined = joiner.join(hits);
        var perQuery = hits.entrySet().stream()
                .map(entry -> new QueryDocuments(entry.getKey().text(), views(entry.getValue().getFirst())))
                .toList();
        int hitCount = perQuery.stream().mapToInt(result -> result.documents().size()).sum();
        return new RetrievalResult(request.question(), queryTexts(queries), perQuery, views(combined),
                hitCount - combined.size(), retrievalLatency);
    }

    RerankingResult rerank(RerankRequest request) {
        var query = new Query(request.question());
        var retriever = retriever(request.topK(), request.similarityThreshold());
        long start = System.nanoTime();
        var hits = retriever.retrieve(query);
        long retrievalLatency = elapsedMs(start);

        start = System.nanoTime();
        var ranked = reranker.rank(query, hits);
        long rerankingLatency = elapsedMs(start);
        var after = ranked.stream()
                .map(result -> new RankedDocument(RetrievedDocument.from(result.document()), result.rerankingScore()))
                .toList();
        return new RerankingResult(request.question(), views(hits), after, retrievalLatency, rerankingLatency);
    }

    Answer ask(AskRequest request) {
        long start = System.nanoTime();
        var advisor = advisor(request.question(), request.topK(), request.similarityThreshold(),
                Boolean.TRUE.equals(request.allowEmptyContext())).documentJoiner(joiner);
        var client = requireChatClient();
        if (Boolean.TRUE.equals(request.enableRewrite())) {
            advisor.queryTransformers(AdvancedRagConfig.rewriter(client));
        }
        if (Boolean.TRUE.equals(request.enableExpansion())) {
            advisor.queryExpander(AdvancedRagConfig.expander(client, request.numberOfQueries()));
        }

        int finalTopK = AdvancedRagConfig.valueOrDefault(request.finalTopK(), 3);
        var processors = new ArrayList<DocumentPostProcessor>();
        if (Boolean.TRUE.equals(request.enableReranking())) {
            processors.add(reranker);
        }
        processors.add((query, documents) -> documents.stream().limit(finalTopK).toList());
        return generate(request.question(), client, advisor.documentPostProcessors(processors).build(), start);
    }

    private RetrievalAugmentationAdvisor.Builder advisor(String question, BigDecimal topK, BigDecimal threshold,
            boolean allowEmptyContext) {
        return RetrievalAugmentationAdvisor.builder()
                .documentRetriever(retriever(topK, threshold))
                .queryAugmenter(AdvancedRagConfig.augmenter(question, allowEmptyContext, json))
                // Run retrieval on the request thread without allocating a pool per advisor.
                .taskExecutor(new SyncTaskExecutor());
    }

    private Answer generate(String question, ChatClient client, RetrievalAugmentationAdvisor advisor, long start) {
        ChatClientResponse result;
        try {
            result = client.prompt().system(AdvancedRagConfig.SYSTEM_PROMPT).messages(new UserMessage(question))
                    .advisors(advisor).call().chatClientResponse();
        } catch (CompletionException exception) {
            // The advisor wraps retrieval in a CompletableFuture, even with synchronous execution.
            if (exception.getCause() instanceof RuntimeException cause) {
                throw cause;
            }
            throw exception;
        }
        var response = ChatResponses.describe("advanced_rag", result.chatResponse(), start);
        if (response.answer() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The chat model returned no answer.");
        }
        List<RetrievedDocument> documents = null;
        if (result.context().get(RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT) instanceof List<?> context) {
            documents = context.stream().map(Document.class::cast).map(RetrievedDocument::from).toList();
        }
        return new Answer(question, response.answer(), documents, documents == null ? null : documents.size(),
                response.model(), response.usage(), response.latencyMs());
    }

    private List<Query> expand(String question, BigDecimal numberOfQueries) {
        return AdvancedRagConfig.expander(requireChatClient(), numberOfQueries).expand(new Query(question));
    }

    private DocumentRetriever retriever(BigDecimal topK, BigDecimal threshold) {
        VectorStore store = vectorStore.getIfAvailable();
        if (store == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "Advanced RAG retrieval requires the embedding integration.");
        }
        var retriever = AdvancedRagConfig.retriever(store, topK, threshold);
        return query -> {
            try {
                return retriever.retrieve(query);
            } catch (DataAccessResourceFailureException exception) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The vector store is unavailable.");
            }
        };
    }

    private ChatClient requireChatClient() {
        ChatClient client = chatClient.getIfAvailable();
        if (client == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "This Advanced RAG endpoint requires the chat integration.");
        }
        return client;
    }

    private static List<String> queryTexts(List<Query> queries) {
        return queries.stream().map(Query::text).toList();
    }

    private static List<RetrievedDocument> views(List<Document> documents) {
        return documents.stream().map(RetrievedDocument::from).toList();
    }

    private static long elapsedMs(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
