package com.fiat.spring_ai_learning.rag.advisor;

import com.fiat.spring_ai_learning.rag.advisor.RagAdvisorDtos.Answer;
import com.fiat.spring_ai_learning.rag.advisor.RagAdvisorDtos.AskRequest;
import com.fiat.spring_ai_learning.rag.advisor.RagAdvisorDtos.DefaultRequest;
import com.fiat.spring_ai_learning.rag.advisor.RagAdvisorDtos.FilterRequest;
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
@RequestMapping(path = "/api/v1/ai/rag/advisor", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
public class RagAdvisorController {

    private final RagAdvisorService service;

    RagAdvisorController(RagAdvisorService service) {
        this.service = service;
    }

    @PostMapping("/ask")
    Answer ask(@Valid @RequestBody AskRequest request) {
        return service.ask(request);
    }

    @PostMapping("/default")
    Answer askWithDefaultAdvisor(@Valid @RequestBody DefaultRequest request) {
        return service.askWithDefaultAdvisor(request.question());
    }

    @PostMapping("/filter")
    Answer askWithFilter(@Valid @RequestBody FilterRequest request) {
        return service.askWithFilter(request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadableRequest() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Send a valid JSON body for this endpoint.");
    }
}
