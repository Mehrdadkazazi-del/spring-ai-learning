package com.fiat.spring_ai_learning;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"LLM_API_KEY=", "LLM_BASE_URL=", "LLM_MODEL="})
@ActiveProfiles("dev")
class LocalPromptEngineeringTests {

    @Autowired
    private WebApplicationContext context;

    @Test
    void previewsAndBudgetWorkWithoutCredentialsAndInferenceRoutesReturn503() throws Exception {
        assertThat(context.getBeansOfType(ChatModel.class)).isEmpty();
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        String root = "/api/v1/ai/engineering/";
        mvc.perform(post(root + "preview").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":\"V1\",\"message\":\"Question?\"}")).andExpect(status().isOk());
        mvc.perform(post(root + "budget").contentType(MediaType.APPLICATION_JSON)
                .content("{\"message\":\"Question?\"}")).andExpect(status().isOk());
        mvc.perform(post(root + "injection-lab").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":\"V1\",\"scenario\":\"BENIGN_CONTROL\"}")).andExpect(status().isOk());
        mvc.perform(post(root + "classify").contentType(MediaType.APPLICATION_JSON)
                .content("{\"strategy\":\"ZERO_SHOT\",\"message\":\"Question?\"}"))
                .andExpect(status().isServiceUnavailable());
        for (String path : new String[]{"grounded", "compare"}) {
            mvc.perform(post(root + path).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"message\":\"Question?\"}"))
                    .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.detail").value("AI chat is disabled."));
        }
        mvc.perform(post(root + "injection-lab").contentType(MediaType.APPLICATION_JSON)
                .content("{\"version\":\"V1\",\"scenario\":\"BENIGN_CONTROL\",\"operation\":\"INFER\"}"))
                .andExpect(status().isServiceUnavailable());
    }
}
