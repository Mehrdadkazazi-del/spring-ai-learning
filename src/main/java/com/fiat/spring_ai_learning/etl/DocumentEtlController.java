package com.fiat.spring_ai_learning.etl;

import com.fiat.spring_ai_learning.etl.DocumentEtlDtos.Chunk;
import com.fiat.spring_ai_learning.etl.DocumentEtlDtos.IngestResponse;
import com.fiat.spring_ai_learning.etl.DocumentEtlDtos.PreviewResponse;
import com.fiat.spring_ai_learning.etl.DocumentEtlDtos.UploadRequest;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(path = "/api/v1/ai/etl", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
public class DocumentEtlController {

    private final DocumentEtlService service;

    DocumentEtlController(DocumentEtlService service) {
        this.service = service;
    }

    @PostMapping("/preview")
    PreviewResponse preview(@Valid @ModelAttribute UploadRequest request) {
        var chunks = service.prepareChunks(request).stream()
                .map(document -> new Chunk(document.getId(), document.getText(), document.getMetadata()))
                .toList();
        return new PreviewResponse(chunks);
    }

    @PostMapping("/ingest")
    IngestResponse ingest(@Valid @ModelAttribute UploadRequest request) {
        return new IngestResponse(service.ingest(request));
    }
}
