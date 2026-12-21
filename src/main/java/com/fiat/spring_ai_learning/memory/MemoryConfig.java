package com.fiat.spring_ai_learning.memory;

import com.fiat.spring_ai_learning.service.FiatChatInstructions;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.session.DefaultSessionService;
import org.springframework.ai.session.EventFilter;
import org.springframework.ai.session.InMemorySessionRepository;
import org.springframework.ai.session.SessionRepository;
import org.springframework.ai.session.SessionService;
import org.springframework.ai.session.advisor.SessionAdvisors;
import org.springframework.ai.session.jdbc.JdbcSessionRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

@Configuration(proxyBeanMethods = false)
@Profile("dev")
class MemoryConfig {

    @Bean
    @Profile("!postgres-memory")
    SessionRepository sessionRepository() {
        return InMemorySessionRepository.builder().build();
    }

    @Bean
    @Profile("postgres-memory")
    SessionRepository postgresSessionRepository(
            @Value("${MEMORY_DB_URL:jdbc:postgresql://127.0.0.1:5433/spring_ai_learning}") String url,
            @Value("${MEMORY_DB_USER}") String username,
            @Value("${MEMORY_DB_PASSWORD}") String password) {
        var dataSource = new DriverManagerDataSource(url, username, password);
        new ResourceDatabasePopulator(new ClassPathResource(
                "org/springframework/ai/session/jdbc/schema-postgresql.sql")).execute(dataSource);
        return JdbcSessionRepository.builder().dataSource(dataSource).build();
    }

    @Bean
    SessionService sessionService(SessionRepository repository) {
        return DefaultSessionService.builder().sessionRepository(repository).build();
    }

    @Bean
    @Profile("openai")
    @ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "openai")
    @ConditionalOnProperty(name = "spring.ai.chat.client.enabled", havingValue = "true")
    ChatClient memoryChatClient(ChatClient.Builder builder, SessionService sessions) {
        var advisors = SessionAdvisors.builder(sessions)
                .memory(memory -> memory.eventFilter(EventFilter.lastN(2)))
                .build();
        return builder.defaultSystem(FiatChatInstructions.SYSTEM_PROMPT).defaultAdvisors(advisors).build();
    }
}
