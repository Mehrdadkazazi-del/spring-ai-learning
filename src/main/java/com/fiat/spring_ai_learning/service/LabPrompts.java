package com.fiat.spring_ai_learning.service;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fiat.spring_ai_learning.dto.prompt.PromptMessageView;
import com.fiat.spring_ai_learning.dto.prompt.PromptPreviewResult;
import com.fiat.spring_ai_learning.dto.prompt.RoleChatRequest.Role;
import com.fiat.spring_ai_learning.dto.prompt.TemplateChatRequest.Experience;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.chat.prompt.SystemPromptTemplate;
import org.springframework.core.io.ClassPathResource;

public final class LabPrompts {

    private final PromptTemplate explainConcept = new PromptTemplate(new ClassPathResource("prompts/explain-concept.st"));
    private final SystemPromptTemplate systemRole = new SystemPromptTemplate(new ClassPathResource("prompts/system-role.st"));
    private final SystemPromptTemplate classification =
            new SystemPromptTemplate(new ClassPathResource("prompts/few-shot-classification.st"));

    public PromptPreviewResult preview(Role role, String message) {
        Prompt prompt = new Prompt(List.of(roleSystemMessage(role), new UserMessage(message)));
        return new PromptPreviewResult(prompt.getInstructions().stream()
                .map(item -> new PromptMessageView(item.getMessageType().getValue(), item.getText()))
                .toList());
    }

    Message roleSystemMessage(Role role) {
        String instruction = switch (role) {
            case JAVA_MENTOR -> "You are a Java mentor. Explain Java concepts with practical examples.";
            case DATABASE_EXPERT -> "You are a database expert. Explain database behavior and trade-offs.";
            case SYSTEM_DESIGN_INTERVIEWER -> "You are a system design interviewer. Ask about requirements and trade-offs.";
            case FINANCIAL_ASSISTANT -> "You are a financial assistant. Explain financial concepts with fictional examples.";
        };
        return systemRole.createMessage(Map.of("roleInstruction", instruction));
    }

    Prompt conceptPrompt(String concept, Experience experience, String language) {
        Map<String, Object> variables = Map.of("concept", concept, "experience",
                experience.name().toLowerCase(Locale.ROOT), "language", language);
        return new Prompt(List.of(new SystemMessage(FiatChatInstructions.SYSTEM_PROMPT),
                explainConcept.createMessage(variables)));
    }

    Prompt classificationPrompt(String message) {
        List<Message> messages = List.of(
                classification.createMessage(),
                new UserMessage("How many successful withdrawals happened yesterday?"),
                new AssistantMessage("TRANSACTION_STATISTICS"),
                new UserMessage("What are the withdrawal rules?"),
                new AssistantMessage("BUSINESS_RULES"),
                new UserMessage(message));
        return new Prompt(messages);
    }
}
