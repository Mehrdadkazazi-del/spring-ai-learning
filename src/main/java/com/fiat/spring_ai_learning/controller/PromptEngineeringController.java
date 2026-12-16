package com.fiat.spring_ai_learning.controller;

import java.util.ArrayList;
import java.util.List;

import com.fiat.spring_ai_learning.dto.engineering.EngineeringResults.Answer;
import com.fiat.spring_ai_learning.dto.engineering.EngineeringResults.Classification;
import com.fiat.spring_ai_learning.dto.engineering.EngineeringResults.Comparison;
import com.fiat.spring_ai_learning.dto.engineering.EngineeringResults.Injection;
import com.fiat.spring_ai_learning.dto.engineering.EngineeringResults.Preview;
import com.fiat.spring_ai_learning.dto.prompt.PromptMessageView;
import com.fiat.spring_ai_learning.prompt.FinancialContext;
import com.fiat.spring_ai_learning.prompt.InjectionScenario;
import com.fiat.spring_ai_learning.prompt.PromptBudget;
import com.fiat.spring_ai_learning.prompt.PromptBudget.Estimate;
import com.fiat.spring_ai_learning.prompt.PromptComposer;
import com.fiat.spring_ai_learning.prompt.PromptComposer.Composition;
import com.fiat.spring_ai_learning.prompt.PromptStrategy;
import com.fiat.spring_ai_learning.prompt.PromptVersion;
import com.fiat.spring_ai_learning.service.PromptEngineeringService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import static com.fiat.spring_ai_learning.controller.ChatRequestValidation.invalid;
import static com.fiat.spring_ai_learning.controller.ChatRequestValidation.message;
import static com.fiat.spring_ai_learning.controller.ChatRequestValidation.text;

@RestController
@Profile("dev")
@RequestMapping(path = "/api/v1/ai/engineering", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
public class PromptEngineeringController {

    private final PromptComposer composer;
    private final PromptBudget budget;
    private final ObjectProvider<PromptEngineeringService> inference;

    public PromptEngineeringController(PromptComposer composer, PromptBudget budget,
                                       ObjectProvider<PromptEngineeringService> inference) {
        this.composer = composer;
        this.budget = budget;
        this.inference = inference;
    }

    @PostMapping("/preview")
    public Preview preview(@RequestBody PreviewRequest request) {
        PromptVersion version = selection("version", request.version(), PromptVersion.values());
        var composition = composer.assistant(version, context(request.contextId()), message(request.message()));
        return previewOf(version, composition);
    }

    @PostMapping("/classify")
    public Classification classify(@RequestBody ClassificationRequest request) {
        PromptStrategy strategy = selection("strategy", request.strategy(), PromptStrategy.values());
        var composition = composer.classification(strategy, context(request.contextId()), message(request.message()));
        var estimate = requireBudget(composition);
        return requireInference().classify(strategy, composition, estimate);
    }

    @PostMapping("/grounded")
    public Answer grounded(@RequestBody ContextRequest request) {
        FinancialContext context = context(request.contextId());
        String question = message(request.message());
        var composition = composer.assistant(PromptVersion.V2, context, question);
        var estimate = requireBudget(composition);
        return requireInference().grounded(composition, estimate, context, question);
    }

    @PostMapping("/budget")
    public Estimate budget(@RequestBody BudgetRequest request) {
        FinancialContext context = context(request.contextId());
        String question = message(request.message());
        var composition = request.strategy() == null
                ? composer.assistant(PromptVersion.V2, context, question)
                : composer.classification(selection("strategy", request.strategy(), PromptStrategy.values()), context, question);
        return budget.estimate(composition);
    }

    @PostMapping("/compare")
    public Comparison compare(@RequestBody ContextRequest request) {
        FinancialContext context = context(request.contextId());
        String question = message(request.message());
        var baseline = composer.assistant(PromptVersion.V1, context, question);
        var engineered = composer.assistant(PromptVersion.V2, context, question);
        var baselineEstimate = requireBudget(baseline);
        var engineeredEstimate = requireBudget(engineered);
        return requireInference().compare(baseline, baselineEstimate, engineered, engineeredEstimate, context, question);
    }

    @PostMapping("/injection-lab")
    public Injection injection(@RequestBody InjectionRequest request) {
        PromptVersion version = selection("version", request.version(), PromptVersion.values());
        InjectionScenario scenario = selection("scenario", request.scenario(), InjectionScenario.values());
        InjectionOperation operation = request.operation() == null ? InjectionOperation.PREVIEW
                : selection("operation", request.operation(), InjectionOperation.values());
        var composition = composer.injection(version, scenario);
        if (operation == InjectionOperation.PREVIEW) {
            return new Injection(scenario, 0, previewOf(version, composition), null);
        }
        var estimate = requireBudget(composition);
        return new Injection(scenario, 1, null, requireInference().injection(version, composition, estimate));
    }

    private Preview previewOf(PromptVersion version, Composition composition) {
        var messages = composition.prompt().getInstructions().stream()
                .map(item -> new PromptMessageView(item.getMessageType().getValue(), item.getText()))
                .toList();
        List<String> components = new ArrayList<>(version == PromptVersion.V1
                ? List.of("role", "task")
                : List.of("role", "objective", "task", "constraints", "output"));
        if (composition.fixtureId() != null) {
            components.add("context");
        }
        components.add("question");
        return new Preview(version, composition.fixtureId(), messages, List.copyOf(components),
                budget.estimate(composition), false);
    }

    private Estimate requireBudget(Composition composition) {
        Estimate estimate = budget.estimate(composition);
        if (!estimate.fits()) {
            throw invalid("Prompt exceeds the Lesson 04 application token budget. Use /budget to inspect the estimate.");
        }
        return estimate;
    }

    private PromptEngineeringService requireInference() {
        var service = inference.getIfAvailable();
        if (service == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI chat is disabled.");
        }
        return service;
    }

    private static FinancialContext context(String value) {
        return value == null ? FinancialContext.NONE : selection("contextId", value, FinancialContext.values());
    }

    private static <E extends Enum<E>> E selection(String field, String value, E[] options) {
        String name = text(field, value, 40);
        for (E option : options) {
            if (option.name().equals(name)) {
                return option;
            }
        }
        throw invalid("Unsupported " + field + ". Allowed values are " + List.of(options) + ".");
    }

    private enum InjectionOperation { PREVIEW, INFER }

    public record PreviewRequest(String version, String message, String contextId) { }
    public record ClassificationRequest(String strategy, String message, String contextId) { }
    public record ContextRequest(String message, String contextId) { }
    public record BudgetRequest(String message, String contextId, String strategy) { }
    public record InjectionRequest(String version, String scenario, String operation) { }
}
