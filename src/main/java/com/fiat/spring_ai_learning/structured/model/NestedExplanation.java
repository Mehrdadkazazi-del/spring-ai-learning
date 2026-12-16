package com.fiat.spring_ai_learning.structured.model;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record NestedExplanation(@NotNull @Valid ConceptExplanation explanation, @NotNull @Valid Example example) {

    // Jackson can also populate a mutable JavaBean nested inside a record.
    public static final class Example {

        @NotBlank @Size(max = 300)
        private String input;

        @NotBlank @Size(max = 300)
        private String output;

        public String getInput() {
            return input;
        }

        public void setInput(String input) {
            this.input = input;
        }

        public String getOutput() {
            return output;
        }

        public void setOutput(String output) {
            this.output = output;
        }
    }
}
