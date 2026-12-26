package com.fiat.spring_ai_learning.rag.advisor;

import java.util.ArrayList;
import java.util.List;

import com.fiat.spring_ai_learning.rag.advisor.RagAdvisorDtos.Answer;
import com.fiat.spring_ai_learning.rag.advisor.RagAdvisorDtos.AskRequest;
import com.fiat.spring_ai_learning.rag.advisor.RagAdvisorDtos.FilterRequest;
import com.fiat.spring_ai_learning.rag.advisor.RagAdvisorDtos.RetrievedDocument;
import com.fiat.spring_ai_learning.service.ChatResponses;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.vectorstore.QuestionAnswerAdvisor;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
class RagAdvisorService {

    private final ObjectProvider<VectorStore> vectorStore;
    private final ObjectProvider<ChatClient> chatClient;
    private final ObjectProvider<ChatClient> defaultAdvisorClient;

    RagAdvisorService(ObjectProvider<VectorStore> vectorStore,
            @Qualifier("fiatChatClient") ObjectProvider<ChatClient> chatClient,
            @Qualifier("ragAdvisorChatClient") ObjectProvider<ChatClient> defaultAdvisorClient) {
        this.vectorStore = vectorStore;
        this.chatClient = chatClient;
        this.defaultAdvisorClient = defaultAdvisorClient;
    }

    Answer ask(AskRequest request) {
        return generate(request.question(), requestWithAdvisor(request));
    }

    Answer askWithDefaultAdvisor(String question) {
        requireVectorStore();
        return generate(question, requireClient(defaultAdvisorClient).prompt());
    }

    Answer askWithFilter(FilterRequest request) {
        var conditions = new ArrayList<String>(2);
        // The DTO restricts values to label characters. The application supplies the keys and operators.
        if (request.category() != null) {
            conditions.add("category == '" + request.category() + "'");
        }
        if (request.sourceId() != null) {
            conditions.add("sourceId == '" + request.sourceId() + "'");
        }
        if (conditions.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Provide category, sourceId, or both.");
        }
        var settings = new AskRequest(request.question(), request.topK(), request.similarityThreshold());
        var prompt = requestWithAdvisor(settings).advisors(advisors -> advisors
                .param(QuestionAnswerAdvisor.FILTER_EXPRESSION, String.join(" && ", conditions)));
        return generate(request.question(), prompt);
    }

    private ChatClient.ChatClientRequestSpec requestWithAdvisor(AskRequest request) {
        VectorStore store = requireVectorStore();
        ChatClient client = requireClient(chatClient);
        var advisor = RagAdvisorConfig.questionAnswerAdvisor(store, request.effectiveTopK(),
                request.effectiveSimilarityThreshold());
        return client.prompt().system(RagAdvisorConfig.SYSTEM_PROMPT).advisors(advisor);
    }

    private Answer generate(String question, ChatClient.ChatClientRequestSpec prompt) {
        long start = System.nanoTime();
        ChatClientResponse result;
        try {
            result = prompt.messages(new UserMessage(question)).call().chatClientResponse();
        } catch (DataAccessResourceFailureException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "The vector store is unavailable.");
        }
        var response = ChatResponses.describe("rag_advisor", result.chatResponse(), start);
        if (response.answer() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The chat model returned no answer.");
        }
        List<RetrievedDocument> documents = retrievedDocuments(result);
        return new Answer(question, response.answer(), response.model(), response.usage(), response.latencyMs(),
                documents, documents == null ? null : documents.size());
    }

    private static List<RetrievedDocument> retrievedDocuments(ChatClientResponse response) {
        if (response.context().get(QuestionAnswerAdvisor.RETRIEVED_DOCUMENTS) instanceof List<?> documents) {
            return documents.stream().map(Document.class::cast).map(RetrievedDocument::from).toList();
        }
        return null;
    }

    private VectorStore requireVectorStore() {
        VectorStore store = vectorStore.getIfAvailable();
        if (store == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Advisor RAG requires the embedding integration.");
        }
        return store;
    }

    private static ChatClient requireClient(ObjectProvider<ChatClient> provider) {
        ChatClient client = provider.getIfAvailable();
        if (client == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Advisor RAG requires the chat integration.");
        }
        return client;
    }
}
