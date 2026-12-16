package com.fiat.spring_ai_learning.structured;

import java.util.List;
import java.util.Map;

import com.fiat.spring_ai_learning.dto.ChatRequest;
import com.fiat.spring_ai_learning.prompt.FinancialContext;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Comparison;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Conversion;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Format;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Inference;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Schema;
import com.fiat.spring_ai_learning.structured.dto.StructuredResults.Validation;
import com.fiat.spring_ai_learning.structured.model.ConceptExplanation;
import com.fiat.spring_ai_learning.structured.model.FinancialIntent;
import com.fiat.spring_ai_learning.structured.model.GroundedFinancialAnswer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Profile("dev")
@RequestMapping("/api/v1/ai/structured")
public class StructuredOutputController {

    private static final int MAX_IDENTIFIER_LENGTH = 40;
    private static final int MAX_QUESTION_LENGTH = 4_000;

    private final StructuredOutputLab lab;
    private final ObjectProvider<StructuredOutputService> serviceProvider;

    public StructuredOutputController(StructuredOutputLab lab, ObjectProvider<StructuredOutputService> serviceProvider) {
        this.lab = lab;
        this.serviceProvider = serviceProvider;
    }

    @PostMapping("/schema")
    Schema schema(@RequestBody TypeRequest request) {
        return lab.schema(outputType(request.outputType()));
    }

    @PostMapping("/format")
    Format format(@RequestBody TypeRequest request) {
        return lab.format(outputType(request.outputType()));
    }

    @PostMapping("/convert")
    Conversion<?> convert(@RequestBody RawRequest request) {
        return lab.convert(outputType(request.outputType()), raw(request.raw()));
    }

    @PostMapping("/validate")
    Validation validate(@RequestBody RawRequest request) {
        var type = outputType(request.outputType());
        if (type != StructuredOutputType.GROUNDED && request.contextId() != null) {
            throw StructuredOutputException.badRequest("UNEXPECTED_CONTEXT", "Only GROUNDED accepts contextId.");
        }
        return lab.validate(type, raw(request.raw()), context(request.contextId()).fixtureId());
    }

    @PostMapping("/bean")
    Inference<ConceptExplanation> bean(@RequestBody ChatRequest request) {
        String question = question(request.message());
        return requireService().bean(question);
    }

    @PostMapping("/entity")
    Inference<ConceptExplanation> entity(@RequestBody ChatRequest request) {
        String question = question(request.message());
        return requireService().entity(question);
    }

    @PostMapping("/map")
    Inference<Map<String, Object>> map(@RequestBody ChatRequest request) {
        String question = question(request.message());
        return requireService().map(question);
    }

    @PostMapping("/list")
    Inference<List<String>> list(@RequestBody ChatRequest request) {
        String question = question(request.message());
        return requireService().list(question);
    }

    @PostMapping("/generic")
    Inference<List<ConceptExplanation>> generic(@RequestBody ChatRequest request) {
        String question = question(request.message());
        return requireService().generic(question);
    }

    @PostMapping("/native")
    Inference<ConceptExplanation> nativeOutput(@RequestBody NativeRequest request) {
        String question = question(request.message());
        var mode = request.mode() == null ? StructuredOutputMode.JSON_SCHEMA
                : selection(request.mode(), StructuredOutputMode.values(), "UNSUPPORTED_MODE");
        if (mode == StructuredOutputMode.PROMPT) {
            throw StructuredOutputException.badRequest("UNSUPPORTED_MODE", "Choose JSON_OBJECT or JSON_SCHEMA.");
        }
        return requireService().nativeOutput(question, mode);
    }

    @PostMapping("/intent")
    Inference<FinancialIntent> intent(@RequestBody ChatRequest request) {
        String question = question(request.message());
        return requireService().intent(question);
    }

    @PostMapping("/grounded")
    Inference<GroundedFinancialAnswer> grounded(@RequestBody GroundedRequest request) {
        String question = question(request.message());
        var context = context(request.contextId());
        return requireService().grounded(question, context);
    }

    @PostMapping("/compare")
    Comparison compare(@RequestBody ChatRequest request) {
        String question = question(request.message());
        return requireService().compare(question);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ProblemDetail unreadableBody() {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Send a JSON body matching the endpoint contract.");
        problem.setProperty("code", "INVALID_REQUEST_BODY");
        return problem;
    }

    private StructuredOutputService requireService() {
        var service = serviceProvider.getIfAvailable();
        if (service == null) {
            throw StructuredOutputException.unavailable();
        }
        return service;
    }

    private static StructuredOutputType outputType(String value) {
        return selection(value, StructuredOutputType.values(), "UNSUPPORTED_OUTPUT_TYPE");
    }

    private static FinancialContext context(String value) {
        return value == null ? FinancialContext.NONE
                : selection(value, FinancialContext.values(), "UNSUPPORTED_CONTEXT");
    }

    private static <E extends Enum<E>> E selection(String value, E[] allowed, String code) {
        if (value != null && value.length() <= MAX_IDENTIFIER_LENGTH) {
            for (E candidate : allowed) {
                if (candidate.name().equals(value)) {
                    return candidate;
                }
            }
        }
        throw StructuredOutputException.badRequest(code, "Choose a supported identifier for this endpoint.");
    }

    private static String raw(String value) {
        if (value == null || value.length() > StructuredOutputLab.MAX_RAW_LENGTH) {
            throw StructuredOutputException.badRequest("INVALID_RAW_INPUT", "Supply raw text of at most 16000 characters.");
        }
        return value;
    }

    private static String question(String value) {
        if (!StringUtils.hasText(value) || value.length() > MAX_QUESTION_LENGTH) {
            throw StructuredOutputException.badRequest("INVALID_MESSAGE", "Supply a nonblank message of at most 4000 characters.");
        }
        return value;
    }

    record TypeRequest(String outputType) {
    }

    record RawRequest(String outputType, String raw, String contextId) {
    }

    record NativeRequest(String message, String mode) {
    }

    record GroundedRequest(String message, String contextId) {
    }
}
