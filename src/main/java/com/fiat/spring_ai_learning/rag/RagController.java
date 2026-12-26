package com.fiat.spring_ai_learning.rag;

import java.util.List;

import com.fiat.spring_ai_learning.rag.RagDtos.Answer;
import com.fiat.spring_ai_learning.rag.RagDtos.Preview;
import com.fiat.spring_ai_learning.rag.RagDtos.Request;
import com.fiat.spring_ai_learning.rag.RagDtos.RetrievedDocument;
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
@RequestMapping(path = "/api/v1/ai/rag", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
public class RagController {

    private final RagService service;

    RagController(RagService service) {
        this.service = service;
    }

    @PostMapping("/retrieve")
    List<RetrievedDocument> retrieve(@Valid @RequestBody Request request) {
        return service.retrieve(request).stream().map(RetrievedDocument::from).toList();
    }

    @PostMapping("/preview")
    Preview preview(@Valid @RequestBody Request request) {
        return service.preview(request);
    }

    @PostMapping("/ask")
    Answer ask(@Valid @RequestBody Request request) {
        return service.ask(request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadableRequest() {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Send a valid JSON body for this endpoint.");
    }
}
