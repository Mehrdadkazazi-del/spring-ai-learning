package com.fiat.spring_ai_learning.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.fiat.spring_ai_learning.dto.prompt.RoleChatRequest.Role;
import com.fiat.spring_ai_learning.dto.prompt.TemplateChatRequest.Experience;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.template.NoOpTemplateRenderer;
import org.springframework.ai.template.st.StTemplateRenderer;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

class PromptTemplateTests {

    private static final String JSON = """
            {
              "status": "SUCCESS"
            }
            """;

    @Test
    void resourceTemplateAndFluentParametersRenderTheSameLiteralValue() {
        var resource = new ClassPathResource("prompts/explain-concept.st");
        String concept = "JSON " + JSON;
        String expected = new LabPrompts().conceptPrompt(concept, Experience.ADVANCED, "English")
                .getUserMessage().getText();
        AtomicReference<Prompt> captured = new AtomicReference<>();
        ChatClient client = ChatClient.builder(prompt -> {
            captured.set(prompt);
            return new ChatResponse(List.of());
        }).build();

        client.prompt().user(user -> user.text(resource)
                .param("concept", concept)
                .param("experience", "advanced")
                .param("language", "English")).call().chatResponse();

        assertThat(captured.get().getUserMessage().getText()).isEqualTo(expected).contains(JSON);
    }

    @Test
    void defaultRendererRejectsLiteralJsonAsTemplateSource() {
        var template = new PromptTemplate("Example:\n" + JSON + "Explain {topic}.");

        assertThatIllegalArgumentException().isThrownBy(() -> template.render(Map.of("topic", "indexes")))
                .withMessage("The template string is not valid.");
    }

    @Test
    void customDelimitersKeepJsonBracesLiteral() {
        var renderer = StTemplateRenderer.builder().startDelimiterToken('<').endDelimiterToken('>').build();
        var template = PromptTemplate.builder().template(JSON + "Explain <topic>.").renderer(renderer).build();

        assertThat(template.render(Map.of("topic", "indexes"))).isEqualTo(JSON + "Explain indexes.");
    }

    @Test
    void noOpRendererKeepsBothJsonAndPlaceholders() {
        var template = PromptTemplate.builder().template(JSON + "Explain {topic}.")
                .renderer(new NoOpTemplateRenderer()).build();

        assertThat(template.render(Map.of("topic", "indexes"))).isEqualTo(JSON + "Explain {topic}.");
    }

    @Test
    void missingVariableFailsWhenTheDefaultRendererExecutes() {
        var template = new PromptTemplate("Explain {topic} in {language}.");

        assertThatIllegalStateException().isThrownBy(() -> template.render(Map.of("topic", "indexes")))
                .withMessageContaining("Missing variable names").withMessageContaining("language");
    }

    @Test
    void systemTemplateCreatesASystemMessage() {
        var role = new LabPrompts().roleSystemMessage(Role.DATABASE_EXPERT);

        assertThat(role.getMessageType()).isEqualTo(MessageType.SYSTEM);
        assertThat(role.getText()).startsWith("You are a database expert.");
    }
}
