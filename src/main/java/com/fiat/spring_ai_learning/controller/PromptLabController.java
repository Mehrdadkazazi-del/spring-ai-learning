package com.fiat.spring_ai_learning.controller;

import java.math.BigDecimal;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.dto.prompt.ChatOptionsRequest;
import com.fiat.spring_ai_learning.dto.prompt.DirectChatRequest;
import com.fiat.spring_ai_learning.dto.prompt.FewShotChatRequest;
import com.fiat.spring_ai_learning.dto.prompt.PromptPreviewResult;
import com.fiat.spring_ai_learning.dto.prompt.RoleChatRequest;
import com.fiat.spring_ai_learning.dto.prompt.RoleChatRequest.Role;
import com.fiat.spring_ai_learning.dto.prompt.TemplateChatRequest;
import com.fiat.spring_ai_learning.dto.prompt.TemplateChatRequest.Experience;
import com.fiat.spring_ai_learning.service.LabPrompts;
import com.fiat.spring_ai_learning.service.PromptLabService;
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
@RequestMapping(path = "/api/v1/ai/lab", consumes = MediaType.APPLICATION_JSON_VALUE,
        produces = MediaType.APPLICATION_JSON_VALUE)
public class PromptLabController {

    private static final BigDecimal MAX_OUTPUT_TOKENS = BigDecimal.valueOf(ChatOptionsRequest.MAX_OUTPUT_TOKENS);

    private final LabPrompts prompts;
    private final ObjectProvider<PromptLabService> promptLabService;

    public PromptLabController(LabPrompts prompts, ObjectProvider<PromptLabService> promptLabService) {
        this.prompts = prompts;
        this.promptLabService = promptLabService;
    }

    @PostMapping("/chat-model")
    public ChatMetadataResult chatModel(@RequestBody DirectChatRequest request) {
        String input = message(request.message());
        return requireService().chatUsingModel(input);
    }

    @PostMapping("/chat-client")
    public ChatMetadataResult chatClient(@RequestBody DirectChatRequest request) {
        String input = message(request.message());
        return requireService().chatUsingClient(input);
    }

    @PostMapping("/roles")
    public ChatMetadataResult roles(@RequestBody RoleChatRequest request) {
        Role role = role(request.role());
        String input = message(request.message());
        return requireService().chatAsRole(role, input);
    }

    @PostMapping("/preview")
    public PromptPreviewResult preview(@RequestBody RoleChatRequest request) {
        return prompts.preview(role(request.role()), message(request.message()));
    }

    @PostMapping("/template")
    public ChatMetadataResult template(@RequestBody TemplateChatRequest request) {
        String concept = text("concept", request.concept(), 200);
        Experience experience = experience(request.experience());
        String language = text("language", request.language(), 40);
        return requireService().chatFromTemplate(concept, experience, language);
    }

    @PostMapping("/options")
    public ChatMetadataResult options(@RequestBody ChatOptionsRequest request) {
        String input = message(request.message());
        Double temperature = request.temperature();
        if (temperature != null && (!Double.isFinite(temperature) || temperature < 0 || temperature > 2)) {
            throw invalid("temperature must be finite and between 0 and 2.");
        }
        Double topP = request.topP();
        if (topP != null && (!Double.isFinite(topP) || topP <= 0 || topP > 1)) {
            throw invalid("topP must be finite, greater than 0, and at most 1.");
        }
        BigDecimal maxTokens = request.maxTokens();
        if (maxTokens != null && (maxTokens.compareTo(BigDecimal.ONE) < 0
                || maxTokens.compareTo(MAX_OUTPUT_TOKENS) > 0 || maxTokens.stripTrailingZeros().scale() > 0)) {
            throw invalid("maxTokens must be an integer between 1 and " + ChatOptionsRequest.MAX_OUTPUT_TOKENS + ".");
        }
        return requireService().chatWithOptions(input, temperature, maxTokens == null ? null : maxTokens.intValueExact(), topP);
    }

    @PostMapping("/few-shot")
    public ChatMetadataResult fewShot(@RequestBody FewShotChatRequest request) {
        String input = message(request.message());
        return requireService().classifyFewShot(input);
    }

    private static Role role(String value) {
        String name = text("role", value, 40);
        try {
            return Role.valueOf(name);
        } catch (IllegalArgumentException ex) {
            throw invalid("role must be JAVA_MENTOR, DATABASE_EXPERT, SYSTEM_DESIGN_INTERVIEWER, or FINANCIAL_ASSISTANT.");
        }
    }

    private static Experience experience(String value) {
        String name = text("experience", value, 20);
        try {
            return Experience.valueOf(name);
        } catch (IllegalArgumentException ex) {
            throw invalid("experience must be BEGINNER, INTERMEDIATE, or ADVANCED.");
        }
    }

    private PromptLabService requireService() {
        PromptLabService service = promptLabService.getIfAvailable();
        if (service == null) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "AI chat is disabled.");
        }
        return service;
    }
}
