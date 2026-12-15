package com.fiat.spring_ai_learning.config;

import java.net.URI;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;

import com.fiat.spring_ai_learning.service.AiService;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.model.openai.autoconfigure.OpenAiConnectionDetails;
import org.springframework.ai.openai.http.okhttp.OpenAiHttpClientBuilderCustomizer;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.util.Assert;

@Configuration(proxyBeanMethods = false)
@Profile("openai")
@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "openai")
public class AiConfig {

    @Bean
    OpenAiConnectionDetails providerConnection(
            @Value("${spring.ai.openai.base-url}") String baseUrl,
            @Value("${spring.ai.openai.api-key}") String apiKey,
            @Value("${spring.ai.openai.chat.options.model}") String model) {
        Assert.hasText(apiKey, "Set LLM_API_KEY for the openai profile.");
        Assert.hasText(model, "Set LLM_MODEL for the openai profile.");
        String validatedBaseUrl = validateBaseUrl(baseUrl);

        return new OpenAiConnectionDetails() {
            @Override
            public String getBaseUrl() {
                return validatedBaseUrl;
            }

            @Override
            public String getApiKey() {
                return apiKey;
            }
        };
    }

    private static String validateBaseUrl(String baseUrl) {
        URI uri;
        try {
            uri = URI.create(baseUrl.strip());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("LLM_BASE_URL must be a valid HTTP(S) API base URL.");
        }

        Assert.isTrue(("https".equalsIgnoreCase(uri.getScheme()) || "http".equalsIgnoreCase(uri.getScheme()))
                        && uri.getHost() != null && uri.getUserInfo() == null
                        && uri.getQuery() == null && uri.getFragment() == null,
                "LLM_BASE_URL must be an HTTP(S) API base URL without credentials, query, or fragment.");

        String path = uri.getPath().replaceFirst("/+$", "");
        Assert.isTrue(!path.endsWith("/chat/completions")
                        && Arrays.stream(path.split("/")).filter("v1"::equalsIgnoreCase).count() <= 1,
                "LLM_BASE_URL must use the API prefix with at most one /v1 and no /chat/completions suffix.");
        return uri.toASCIIString();
    }

    @Bean
    OpenAiHttpClientBuilderCustomizer providerConnectTimeout() {
        return builder -> builder.interceptor(
                chain -> chain.withConnectTimeout(5, TimeUnit.SECONDS).proceed(chain.request()));
    }

    @Bean
    @ConditionalOnProperty(name = "spring.ai.chat.client.enabled", havingValue = "true")
    ChatClient fiatChatClient(ChatClient.Builder builder) {
        return builder.defaultSystem("""
                You are Fiat's AI assistant.

                Answer questions clearly and accurately.
                Answer in the user's language.
                Never fabricate financial data.
                If you do not have sufficient information,
                explicitly state that you do not know.
                Do not claim access to external systems,
                databases, or tools that are not available.
                """.stripTrailing()).build();
    }

    @Bean
    @ConditionalOnProperty(name = "spring.ai.chat.client.enabled", havingValue = "true")
    AiService aiService(@Qualifier("fiatChatClient") ChatClient chatClient) {
        return new AiService(chatClient);
    }
}
