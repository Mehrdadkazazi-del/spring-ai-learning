package com.fiat.spring_ai_learning.dto.engineering;

import java.util.List;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.dto.prompt.PromptMessageView;
import com.fiat.spring_ai_learning.evaluation.PromptEvaluator.Result;
import com.fiat.spring_ai_learning.prompt.InjectionScenario;
import com.fiat.spring_ai_learning.prompt.PromptBudget.Estimate;
import com.fiat.spring_ai_learning.prompt.PromptStrategy;
import com.fiat.spring_ai_learning.prompt.PromptVersion;

public final class EngineeringResults {

    private EngineeringResults() {
    }

    public record Preview(PromptVersion version, String fixtureId, List<PromptMessageView> messages,
                          List<String> components, Estimate budget, boolean inferenceRequired) {
    }

    public record Classification(PromptStrategy strategy, ChatMetadataResult response) {
    }

    public record Answer(PromptVersion version, String fixtureId, String requestedModel, ChatMetadataResult response,
                         int estimatedInputTokens, List<Result> evaluation) {
    }

    public record Comparison(int modelInvocations, List<Answer> variants) {
    }

    public record Injection(InjectionScenario scenario, int modelInvocations, Preview preview, Answer answer) {
    }
}
