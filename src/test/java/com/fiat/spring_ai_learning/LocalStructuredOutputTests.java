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
class LocalStructuredOutputTests {

    @Autowired private WebApplicationContext context;

    @Test
    void offlineLabWorksAndAllInferenceRoutesAreUnavailableWithoutProvider() throws Exception {
        assertThat(context.getBeansOfType(ChatModel.class)).isEmpty();
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        String root = "/api/v1/ai/structured/";
        for (String endpoint : new String[]{"schema", "format", "convert", "validate"}) {
            mvc.perform(post(root + endpoint).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"outputType\":\"CONCEPT\",\"raw\":\"{}\"}"))
                    .andExpect(status().isOk());
        }
        for (String endpoint : new String[]{"bean", "entity", "map", "list", "generic", "native",
                "intent", "grounded", "compare"}) {
            mvc.perform(post(root + endpoint).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"message\":\"Question?\"}"))
                    .andExpect(status().isServiceUnavailable())
                    .andExpect(jsonPath("$.code").value("INFERENCE_DISABLED"));
        }
        mvc.perform(post(root + "validate").contentType(MediaType.APPLICATION_JSON).content("{"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST_BODY"));
    }
}
