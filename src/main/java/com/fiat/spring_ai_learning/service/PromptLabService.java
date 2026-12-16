package com.fiat.spring_ai_learning.service;

import java.util.List;

import com.fiat.spring_ai_learning.dto.ChatMetadataResult;
import com.fiat.spring_ai_learning.dto.prompt.RoleChatRequest.Role;
import com.fiat.spring_ai_learning.dto.prompt.TemplateChatRequest.Experience;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;

public final class PromptLabService {

    private final ChatModel chatModel;
    private final ChatClient chatClient;
    private final LabPrompts prompts;

    public PromptLabService(ChatModel chatModel, ChatClient chatClient, LabPrompts prompts) {
        this.chatModel = chatModel;
        this.chatClient = chatClient;
        this.prompts = prompts;
    }

    public ChatMetadataResult chatUsingModel(String message) {
        SystemMessage systemMessage = new SystemMessage(FiatChatInstructions.SYSTEM_PROMPT);
        UserMessage userMessage = new UserMessage(message);
        List<Message> messages = List.of(systemMessage, userMessage);
        Prompt prompt = new Prompt(messages);
        return ChatResponses.measure("lab_chat_model", () -> chatModel.call(prompt));
    }

    public ChatMetadataResult chatUsingClient(String message) {
        return ChatResponses.measure("lab_chat_client", () -> chatClient.prompt(message).call().chatResponse());
    }

    public ChatMetadataResult chatAsRole(Role role, String message) {
        return ChatResponses.measure("lab_roles", () -> chatClient.prompt()
                .system(prompts.roleSystemMessage(role).getText())
                .user(message)
                .call()
                .chatResponse());
    }

    public ChatMetadataResult chatFromTemplate(String concept, Experience experience, String language) {
        Prompt prompt = prompts.conceptPrompt(concept, experience, language);
        return ChatResponses.measure("lab_template", () -> chatModel.call(prompt));
    }

    public ChatMetadataResult chatWithOptions(String message, Double temperature, Integer maxTokens, Double topP) {
        var requestOptions = OpenAiChatOptions.builder()
                .temperature(temperature)
                .maxCompletionTokens(maxTokens)
                .topP(topP);
        return ChatResponses.measure("lab_options", () -> chatClient.prompt()
                .user(message)
                .options(requestOptions)
                .call()
                .chatResponse());
    }

    public ChatMetadataResult classifyFewShot(String message) {
        Prompt prompt = prompts.classificationPrompt(message);
        return ChatResponses.measure("lab_few_shot", () -> chatModel.call(prompt));
    }
}
