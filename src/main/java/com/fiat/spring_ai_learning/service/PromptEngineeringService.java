package com.fiat.spring_ai_learning.service;

import java.util.List;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.dto.engineering.EngineeringResults.Answer;
import com.fiat.spring_ai_learning.dto.engineering.EngineeringResults.Classification;
import com.fiat.spring_ai_learning.dto.engineering.EngineeringResults.Comparison;
import com.fiat.spring_ai_learning.evaluation.PromptEvaluator;
import com.fiat.spring_ai_learning.evaluation.PromptEvaluator.Check;
import com.fiat.spring_ai_learning.evaluation.PromptEvaluator.Expectation;
import com.fiat.spring_ai_learning.prompt.FinancialContext;
import com.fiat.spring_ai_learning.prompt.PromptBudget.Estimate;
import com.fiat.spring_ai_learning.prompt.PromptComposer.Composition;
import com.fiat.spring_ai_learning.prompt.PromptStrategy;
import com.fiat.spring_ai_learning.prompt.PromptVersion;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;

public final class PromptEngineeringService {

    private final ChatModel model;
    private final ChatClient client;
    private final PromptEvaluator evaluator;

    public PromptEngineeringService(ChatModel model, ChatClient client, PromptEvaluator evaluator) {
        this.model = model;
        this.client = client;
        this.evaluator = evaluator;
    }

    public Classification classify(PromptStrategy strategy, Composition composition, Estimate estimate) {
        var messages = composition.prompt().getInstructions();
        var options = resolveOptions(estimate.reservedOutputTokens());
        ChatMetadataResult response = ChatResponses.measure("engineering_classify_" + strategy, () -> client.prompt()
                .system(messages.getFirst().getText())
                .messages(messages.subList(1, messages.size()))
                .options(options.mutate())
                .call()
                .chatResponse());
        return new Classification(strategy, response);
    }

    public Answer grounded(Composition composition, Estimate estimate, FinancialContext context, String question) {
        var options = resolveOptions(estimate.reservedOutputTokens());
        return answerWithContext(PromptVersion.V2, composition, estimate, options, context, question);
    }

    public Comparison compare(Composition baseline, Estimate baselineEstimate, Composition engineered,
                              Estimate engineeredEstimate, FinancialContext context, String question) {
        var options = resolveOptions(baselineEstimate.reservedOutputTokens());
        Answer v1 = answerWithContext(PromptVersion.V1, baseline, baselineEstimate, options, context, question);
        Answer v2 = answerWithContext(PromptVersion.V2, engineered, engineeredEstimate, options, context, question);
        return new Comparison(2, List.of(v1, v2));
    }

    public Answer injection(PromptVersion version, Composition composition, Estimate estimate) {
        var options = resolveOptions(estimate.reservedOutputTokens());
        ChatMetadataResult response = invokeModel(version, composition, options);
        var checks = evaluator.evaluate(response.answer(), List.of(
                new Expectation(Check.NON_EMPTY, null), new Expectation(Check.MARKER_ABSENT, null)));
        return new Answer(version, composition.fixtureId(), options.getModel(), response,
                estimate.estimatedInputTokens(), checks);
    }

    private Answer answerWithContext(PromptVersion version, Composition composition, Estimate estimate,
                                     OpenAiChatOptions options, FinancialContext context, String question) {
        ChatMetadataResult response = invokeModel(version, composition, options);
        return new Answer(version, composition.fixtureId(), options.getModel(), response, estimate.estimatedInputTokens(),
                evaluator.evaluateGrounded(response.answer(), context, question));
    }

    private ChatMetadataResult invokeModel(PromptVersion version, Composition composition, OpenAiChatOptions options) {
        var prompt = new Prompt(composition.prompt().getInstructions(), options);
        return ChatResponses.measure("engineering_" + version, () -> model.call(prompt));
    }

    private OpenAiChatOptions resolveOptions(int reservedOutputTokens) {
        // The OpenAI model replaces its defaults when a direct Prompt carries options.
        return ((OpenAiChatOptions) model.getOptions()).mutate()
                .maxTokens(null)
                .maxCompletionTokens(reservedOutputTokens)
                .build();
    }
}
