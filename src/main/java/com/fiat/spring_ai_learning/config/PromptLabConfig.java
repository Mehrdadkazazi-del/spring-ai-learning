package com.fiat.spring_ai_learning.config;

import com.fiat.spring_ai_learning.service.LabPrompts;
import com.fiat.spring_ai_learning.service.PromptLabService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class PromptLabConfig {

    @Bean
    LabPrompts labPrompts() {
        return new LabPrompts();
    }

    @Bean
    @Profile("openai")
    @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "openai")
    @ConditionalOnProperty(name = "spring.ai.chat.client.enabled", havingValue = "true")
    PromptLabService promptLabService(ChatModel model, @Qualifier("fiatChatClient") ChatClient client, LabPrompts prompts) {
        return new PromptLabService(model, client, prompts);
    }
}
