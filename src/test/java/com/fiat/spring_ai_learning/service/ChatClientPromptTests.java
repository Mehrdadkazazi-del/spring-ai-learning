package com.fiat.spring_ai_learning.service;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;

import static org.assertj.core.api.Assertions.assertThat;

class ChatClientPromptTests {

    private final List<Prompt> received = new ArrayList<>();
    private final ChatModel model = new ChatModel() {
        @Override
        public ChatResponse call(Prompt prompt) {
            received.add(prompt);
            return new ChatResponse(List.of());
        }

        @Override
        public ChatOptions getOptions() {
            return OpenAiChatOptions.builder().model("configured-model").temperature(0.7).topP(0.8).build();
        }
    };
    private final ChatClient client = ChatClient.builder(model)
            .defaultSystem("Default system")
            .defaultUser("Default user")
            .defaultOptions(ChatOptions.builder().temperature(0.5).maxTokens(120))
            .build();

    @Test
    void overloadsPreserveDefaultsAndExplicitMessagesHaveTheirOwnPosition() {
        var request = client.prompt().user("Explicit user").call();
        assertThat(received).isEmpty();
        request.chatResponse();
        client.prompt("String input").call().chatResponse();
        client.prompt(new Prompt(List.of(new SystemMessage("Embedded system"), new UserMessage("Embedded user"))))
                .call().chatResponse();

        assertThat(received).hasSize(3);
        assertThat(received.get(0).getInstructions()).extracting(Message::getText)
                .containsExactly("Default system", "Explicit user");
        assertThat(received.get(1).getInstructions()).extracting(Message::getText)
                .containsExactly("Default system", "String input", "Default user");
        assertThat(received.get(2).getInstructions()).extracting(Message::getText)
                .containsExactly("Default system", "Embedded system", "Embedded user", "Default user");
        assertThat(received.get(2).getInstructions()).extracting(Message::getMessageType)
                .containsExactly(MessageType.SYSTEM, MessageType.SYSTEM, MessageType.USER, MessageType.USER);
    }

    @Test
    void explicitPromptCombinesWithClientDefaultsButFluentOptionsReplaceTheClientCustomizer() {
        client.prompt(new Prompt("Prompt options", ChatOptions.builder().temperature(0.2).build()))
                .call().chatResponse();
        client.prompt().user("Fluent options").options(ChatOptions.builder().temperature(0.3))
                .call().chatResponse();
        client.prompt().user("Next request").call().chatResponse();

        assertOptions(received.get(0), 0.2, 120);
        assertOptions(received.get(1), 0.3, null);
        assertOptions(received.get(2), 0.5, 120);
    }

    private static void assertOptions(Prompt prompt, double temperature, Integer maxTokens) {
        ChatOptions options = prompt.getOptions();
        assertThat(options).isInstanceOf(OpenAiChatOptions.class);
        assertThat(options.getModel()).isEqualTo("configured-model");
        assertThat(options.getTemperature()).isEqualTo(temperature);
        assertThat(options.getMaxTokens()).isEqualTo(maxTokens);
        assertThat(options.getTopP()).isEqualTo(0.8);
    }
}
