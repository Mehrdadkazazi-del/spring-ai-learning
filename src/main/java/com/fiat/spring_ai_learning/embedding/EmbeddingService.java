package com.fiat.spring_ai_learning.embedding;

import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.Comparison;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.DocumentInput;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.IndexedDocuments;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.SearchHit;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.SearchInput;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.VectorResult;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
@Profile("embedding")
class EmbeddingService {

    private final EmbeddingModel model;
    private final VectorStore store;
    private final String modelName;

    EmbeddingService(EmbeddingModel model, VectorStore store,
            @Value("${spring.ai.openai.embedding.model}") String modelName) {
        this.model = model;
        this.store = store;
        this.modelName = modelName;
    }

    VectorResult embed(String text) {
        var response = model.embedForResponse(List.of(text));
        float[] vector = response.getResult().getOutput();
        String reportedModel = response.getMetadata().getModel();
        return new VectorResult(reportedModel == null || reportedModel.isBlank() ? modelName : reportedModel,
                vector.length, vector);
    }

    Comparison compare(String text1, String text2) {
        var vectors = model.embed(List.of(text1, text2));
        float[] first = vectors.get(0);
        float[] second = vectors.get(1);
        // The configured model checks the dimensions and rejects zero vectors before this calculation.
        double dot = 0;
        double firstSquared = 0;
        double secondSquared = 0;
        for (int i = 0; i < first.length; i++) {
            dot += (double) first[i] * second[i];
            firstSquared += (double) first[i] * first[i];
            secondSquared += (double) second[i] * second[i];
        }
        double similarity = dot / (Math.sqrt(firstSquared) * Math.sqrt(secondSquared));
        return new Comparison(first.length, Math.clamp(similarity, -1.0, 1.0));
    }

    IndexedDocuments index(List<DocumentInput> inputs) {
        var ids = inputs.stream().map(DocumentInput::id).toList();
        if (ids.stream().distinct().count() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Document IDs must be unique within a request.");
        }
        var documents = inputs.stream().map(input -> Document.builder()
                .id(input.id())
                .text(input.text())
                .metadata(Map.of("category", input.metadata().category(), "source", input.metadata().source()))
                .build()).toList();
        store.add(documents);
        return new IndexedDocuments(ids);
    }

    List<SearchHit> search(SearchInput input) {
        if (!Double.isFinite(input.similarityThreshold())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Similarity threshold must be finite.");
        }
        var request = SearchRequest.builder()
                .query(input.query()).topK(input.topK()).similarityThreshold(input.similarityThreshold())
                .build();
        return Objects.requireNonNullElse(store.similaritySearch(request), List.<Document>of()).stream()
                .map(document -> new SearchHit(document.getId(), document.getText(),
                        document.getMetadata(), document.getScore()))
                .toList();
    }
}
