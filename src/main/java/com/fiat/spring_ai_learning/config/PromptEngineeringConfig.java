package com.fiat.spring_ai_learning.config;

import com.fiat.spring_ai_learning.evaluation.PromptEvaluator;
import com.fiat.spring_ai_learning.prompt.PromptBudget;
import com.fiat.spring_ai_learning.prompt.PromptComposer;
import com.fiat.spring_ai_learning.service.PromptEngineeringService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
public class PromptEngineeringConfig {

    @Bean
    PromptComposer promptComposer(ObjectMapper json) {
        return new PromptComposer(json);
    }

    @Bean
    PromptBudget promptBudget(@Value("${fiat.engineering.application-budget}") int applicationBudget,
                              @Value("${fiat.engineering.reserved-output-tokens}") int reservedOutputTokens) {
        return new PromptBudget(applicationBudget, reservedOutputTokens);
    }

    @Bean
    @Profile("openai")
    @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "openai")
    @ConditionalOnProperty(name = "spring.ai.chat.client.enabled", havingValue = "true")
    PromptEngineeringService promptEngineeringService(ChatModel model, @Qualifier("fiatChatClient") ChatClient client) {
        return new PromptEngineeringService(model, client, new PromptEvaluator());
    }
}
