package com.fiat.spring_ai_learning;

import java.util.Map;

import com.fiat.spring_ai_learning.config.PromptLabConfig;
import com.fiat.spring_ai_learning.controller.PromptLabController;
import com.fiat.spring_ai_learning.service.LabPrompts;
import com.fiat.spring_ai_learning.service.PromptLabService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@ActiveProfiles("dev")
class LocalPromptLabTests {

    @Autowired
    private WebApplicationContext context;

    @Test
    void educationalControllerAndPreviewAreNotRegisteredOutsideDev() {
        new ApplicationContextRunner().withUserConfiguration(PromptLabConfig.class, PromptLabController.class)
                .run(application -> {
                    assertThat(application.getBeansOfType(PromptLabController.class)).isEmpty();
                    assertThat(application.getBeansOfType(LabPrompts.class)).isEmpty();
                });
    }

    @Test
    void previewWorksWithoutAnyProviderBeans() throws Exception {
        assertThat(context.getBeansOfType(ChatModel.class)).isEmpty();
        assertThat(context.getBeansOfType(PromptLabService.class)).isEmpty();

        MockMvcBuilders.webAppContextSetup(context).build()
                .perform(post("/api/v1/ai/lab/preview").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"DATABASE_EXPERT","message":"Explain indexes."}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value("Explain indexes."));
    }

    @Test
    void validInferenceRequestsReportUnavailableWhenAiIsDisabled() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        for (var entry : Map.of(
                "chat-model", "{\"message\":\"Explain indexes\"}",
                "chat-client", "{\"message\":\"Explain indexes\"}",
                "roles", "{\"role\":\"JAVA_MENTOR\",\"message\":\"Explain interfaces\"}",
                "template", "{\"concept\":\"Index\",\"experience\":\"BEGINNER\",\"language\":\"English\"}",
                "options", "{\"message\":\"Explain indexes\"}",
                "few-shot", "{\"message\":\"What are the rules?\"}").entrySet()) {
            mvc.perform(post("/api/v1/ai/lab/" + entry.getKey()).contentType(MediaType.APPLICATION_JSON)
                    .content(entry.getValue()))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.detail").value("AI chat is disabled."));
        }
    }
}
