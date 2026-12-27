package com.fiat.spring_ai_learning.rag.advanced;

import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.Answer;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.AskRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.BasicRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.ExpandRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.ExpansionResult;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RerankRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RerankingResult;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RetrievalResult;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RetrieveRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RewriteRequest;
import com.fiat.spring_ai_learning.rag.advanced.AdvancedRagDtos.RewriteResult;
import jakarta.validation.Valid;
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
@RequestMapping(path = "/api/v1/ai/rag/advanced", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
public class AdvancedRagController {

    private final AdvancedRagService service;

    AdvancedRagController(AdvancedRagService service) {
        this.service = service;
    }

    @PostMapping("/basic")
    Answer basic(@Valid @RequestBody BasicRequest request) {
        return service.basic(request);
    }

    @PostMapping("/rewrite")
    RewriteResult rewrite(@Valid @RequestBody RewriteRequest request) {
        return service.rewrite(request.question());
    }

    @PostMapping("/expand")
    ExpansionResult expand(@Valid @RequestBody ExpandRequest request) {
        return service.expand(request);
    }

    @PostMapping("/retrieve")
    RetrievalResult retrieve(@Valid @RequestBody RetrieveRequest request) {
        return service.retrieve(request);
    }

    @PostMapping("/rerank")
    RerankingResult rerank(@Valid @RequestBody RerankRequest request) {
        return service.rerank(request);
    }

    @PostMapping("/ask")
    Answer ask(@Valid @RequestBody AskRequest request) {
        return service.ask(request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadableRequest() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Send a valid JSON body for this endpoint.");
    }
}
