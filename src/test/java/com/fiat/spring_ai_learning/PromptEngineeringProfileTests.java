package com.fiat.spring_ai_learning;

import com.fiat.spring_ai_learning.controller.PromptEngineeringController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.ai.model.chat=none", "spring.ai.chat.client.enabled=false"})
@ActiveProfiles("openai")
class PromptEngineeringProfileTests {

    @Autowired
    private WebApplicationContext context;

    @Test
    void engineeringRoutesAreNotRegisteredWithoutDev() throws Exception {
        assertThat(context.getBeansOfType(PromptEngineeringController.class)).isEmpty();
        MockMvcBuilders.webAppContextSetup(context).build()
                .perform(post("/api/v1/ai/engineering/preview")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":\"V2\",\"message\":\"Question?\"}"))
                .andExpect(status().isNotFound());
    }
}
