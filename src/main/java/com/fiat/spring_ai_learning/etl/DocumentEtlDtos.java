package com.fiat.spring_ai_learning.etl;

import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

public final class DocumentEtlDtos {

    private DocumentEtlDtos() {
    }

    public record UploadRequest(@NotNull MultipartFile file, @NotBlank @Size(max = 120) String sourceId,
            @NotBlank @Size(max = 80) String category) {
    }

    public record Chunk(String id, String text, Map<String, Object> metadata) {
    }

    public record PreviewResponse(List<Chunk> chunks) {
    }

    public record IngestResponse(int ingestedChunks) {
    }
}
