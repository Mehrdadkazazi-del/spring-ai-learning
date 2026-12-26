package com.fiat.spring_ai_learning.rag;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

import com.fiat.spring_ai_learning.rag.RagDtos.Answer;
import com.fiat.spring_ai_learning.rag.RagDtos.Preview;
import com.fiat.spring_ai_learning.rag.RagDtos.Request;
import com.fiat.spring_ai_learning.rag.RagDtos.RetrievedDocument;
import com.fiat.spring_ai_learning.service.ChatResponses;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class RagService {

    private static final String NO_EVIDENCE = "There is insufficient information in the retrieved documents to answer this question.";

    private final ObjectProvider<VectorStore> vectorStore;
    private final ObjectProvider<ChatClient> chatClient;
    private final RagPromptBuilder promptBuilder;

    RagService(ObjectProvider<VectorStore> vectorStore, @Qualifier("fiatChatClient") ObjectProvider<ChatClient> chatClient,
            RagPromptBuilder promptBuilder) {
        this.vectorStore = vectorStore;
        this.chatClient = chatClient;
        this.promptBuilder = promptBuilder;
    }

    List<Document> retrieve(Request request) {
        VectorStore store = vectorStore.getIfAvailable();
        if (store == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "RAG retrieval requires the embedding integration.");
        }
        var search = SearchRequest.builder()
                .query(request.question())
                .topK(request.topK().intValueExact())
                .similarityThreshold(request.similarityThreshold().doubleValue())
                .build();
        try {
            return Objects.requireNonNullElse(store.similaritySearch(search), List.of());
        } catch (DataAccessResourceFailureException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The vector store is unavailable.");
        }
    }

    Preview preview(Request request) {
        List<Document> documents = retrieve(request);
        var prompt = promptBuilder.build(request.question(), documents);
        return new Preview(request.question(), documents.stream().map(RetrievedDocument::from).toList(),
                prompt.context(), prompt.systemPrompt(), prompt.userPrompt());
    }

    Answer ask(Request request) {
        long start = System.nanoTime();
        List<Document> documents = retrieve(request);
        long retrievalLatencyMs = elapsedMs(start);
        if (documents.isEmpty()) {
            return new Answer(request.question(), NO_EVIDENCE, List.of(), 0, null, null,
                    retrievalLatencyMs, 0, elapsedMs(start));
        }

        ChatClient client = chatClient.getIfAvailable();
        if (client == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "RAG generation requires the chat integration.");
        }
        var prompt = promptBuilder.build(request.question(), documents);
        var response = ChatResponses.measure("rag_ask", () -> client.prompt()
                .system(prompt.systemPrompt())
                .messages(new UserMessage(prompt.userPrompt()))
                .call().chatResponse());
        if (response.answer() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The chat model returned no answer.");
        }
        return new Answer(request.question(), response.answer(), prompt.sources(), documents.size(),
                response.model(), response.usage(), retrievalLatencyMs, response.latencyMs(), elapsedMs(start));
    }

    private static long elapsedMs(long start) {
        return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
