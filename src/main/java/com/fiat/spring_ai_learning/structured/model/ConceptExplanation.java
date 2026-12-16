package com.fiat.spring_ai_learning.structured.model;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ConceptExplanation(
        @NotBlank @Size(max = 100) String concept,
        @NotBlank @Size(max = 1200) String summary,
        @NotNull Difficulty difficulty,
        @NotNull @Size(min = 1, max = 8) List<@NotBlank @Size(max = 240) String> keyPoints) {

    public enum Difficulty {
        BEGINNER, INTERMEDIATE, ADVANCED
    }
}
