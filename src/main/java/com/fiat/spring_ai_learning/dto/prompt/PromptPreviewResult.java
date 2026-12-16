package com.fiat.spring_ai_learning.dto.prompt;

import java.util.List;

public record PromptPreviewResult(List<PromptMessageView> messages) {

    public PromptPreviewResult {
        messages = List.copyOf(messages);
    }
}
