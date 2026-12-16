package com.fiat.spring_ai_learning.service;

import java.util.ArrayList;
import java.util.List;

import com.fiat.spring_ai_learning.dto.prompt.RoleChatRequest.Role;
import com.fiat.spring_ai_learning.dto.prompt.TemplateChatRequest.Experience;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import static org.assertj.core.api.Assertions.assertThat;

class PromptLabServiceTests {

    private final List<Prompt> prompts = new ArrayList<>();
    private PromptLabService service;

    @BeforeEach
    void setUp() {
        ChatModel model = prompt -> {
            prompts.add(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage("Stub answer"))));
        };
        ChatClient client = ChatClient.builder(model).defaultSystem(FiatChatInstructions.SYSTEM_PROMPT).build();
        service = new PromptLabService(model, client, new LabPrompts());
    }

    @Test
    void directCallConstructsAConcretePromptWithoutRuntimeOptions() {
        assertThat(service.chatUsingModel("Explain replication").answer()).isEqualTo("Stub answer");

        assertThat(prompts).hasSize(1);
        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getOptions()).isNull();
        assertThat(prompt.getInstructions()).extracting(Message::getMessageType)
                .containsExactly(MessageType.SYSTEM, MessageType.USER);
        assertThat(prompt.getSystemMessage().getText()).isEqualTo(FiatChatInstructions.SYSTEM_PROMPT);
        assertThat(prompt.getUserMessage().getText()).isEqualTo("Explain replication");
    }

    @Test
    void requestSpecificRoleReplacesClientDefaultAndKeepsFinancialGuardrails() {
        service.chatAsRole(Role.FINANCIAL_ASSISTANT, "Explain fees");

        assertThat(prompts).hasSize(1);
        Prompt prompt = prompts.getFirst();
        assertThat(prompt.getInstructions()).extracting(Message::getMessageType)
                .containsExactly(MessageType.SYSTEM, MessageType.USER);
        assertThat(prompt.getSystemMessage().getText()).contains("You are a financial assistant.",
                "Never fabricate financial data", "unavailable systems")
                .doesNotContain("You are Fiat's AI assistant.");
    }

    @Test
    void classifiesWithOrderedFictionalExamples() {
        service.classifyFewShot("چند برداشت موفق امروز داشتیم؟");

        assertThat(prompts).hasSize(1);
        assertThat(prompts.getFirst().getInstructions()).extracting(Message::getMessageType)
                .containsExactly(MessageType.SYSTEM, MessageType.USER, MessageType.ASSISTANT,
                        MessageType.USER, MessageType.ASSISTANT, MessageType.USER);
        assertThat(prompts.getFirst().getInstructions()).extracting(Message::getText)
                .containsSubsequence("TRANSACTION_STATISTICS", "BUSINESS_RULES", "چند برداشت موفق امروز داشتیم؟");
    }

    @Test
    void dynamicTemplateRendersBeforeCallingTheModel() {
        service.chatFromTemplate("Database Index", Experience.INTERMEDIATE, "Persian");

        assertThat(prompts).hasSize(1);
        assertThat(prompts.getFirst().getUserMessage().getText()).contains("Explain Database Index",
                "intermediate experience", "Use the Persian language.");
    }
}
