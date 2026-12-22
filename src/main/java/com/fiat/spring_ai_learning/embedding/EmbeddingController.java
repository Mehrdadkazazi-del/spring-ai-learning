package com.fiat.spring_ai_learning.embedding;

import java.util.List;

import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.CompareRequest;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.Comparison;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.EmbedRequest;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.IndexRequest;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.IndexedDocuments;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.SearchHit;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.SearchInput;
import com.fiat.spring_ai_learning.embedding.EmbeddingDtos.VectorResult;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("embedding")
@RequestMapping(path = "/api/v1/ai/embedding", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
public class EmbeddingController {

    private final EmbeddingService service;

    EmbeddingController(EmbeddingService service) {
        this.service = service;
    }

    @PostMapping("/embed")
    VectorResult embed(@Valid @RequestBody EmbedRequest request) {
        return service.embed(request.text());
    }

    @PostMapping("/compare")
    Comparison compare(@Valid @RequestBody CompareRequest request) {
        return service.compare(request.text1(), request.text2());
    }

    @PostMapping("/documents")
    IndexedDocuments index(@Valid @RequestBody IndexRequest request) {
        return service.index(request.documents());
    }

    @PostMapping("/search")
    List<SearchHit> search(@Valid @RequestBody SearchInput request) {
        return service.search(request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadableRequest() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Send a valid JSON body for this endpoint.");
    }
}
