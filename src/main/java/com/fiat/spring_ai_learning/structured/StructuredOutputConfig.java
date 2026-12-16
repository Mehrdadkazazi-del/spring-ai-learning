package com.fiat.spring_ai_learning.structured;

import com.fiat.spring_ai_learning.prompt.PromptComposer;
import jakarta.validation.Validator;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
class StructuredOutputConfig {

    @Bean
    StructuredOutputValidator structuredOutputValidator(Validator beanValidator) {
        return new StructuredOutputValidator(beanValidator);
    }

    @Bean
    StructuredOutputLab structuredOutputLab(ObjectMapper json, StructuredOutputValidator validator) {
        return new StructuredOutputLab(json, validator);
    }

    @Bean
    @Profile("openai")
    @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "openai")
    @ConditionalOnProperty(name = "spring.ai.chat.client.enabled", havingValue = "true")
    StructuredOutputService structuredOutputService(ChatModel model, @Qualifier("fiatChatClient") ChatClient client,
                                                     StructuredOutputLab lab, StructuredOutputValidator validator,
                                                     PromptComposer composer) {
        return new StructuredOutputService(model, client, lab, validator, composer);
    }
}
