package com.fiat.spring_ai_learning;

import com.fiat.spring_ai_learning.structured.StructuredOutputController;
import com.fiat.spring_ai_learning.structured.StructuredOutputLab;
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
class StructuredOutputProfileTests {

    @Autowired private WebApplicationContext context;

    @Test
    void lessonRoutesAndLabAreAbsentWithoutDev() throws Exception {
        assertThat(context.getBeansOfType(StructuredOutputController.class)).isEmpty();
        assertThat(context.getBeansOfType(StructuredOutputLab.class)).isEmpty();
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        for (String endpoint : new String[]{"schema", "bean", "native", "compare"}) {
            mvc.perform(post("/api/v1/ai/structured/" + endpoint).contentType(MediaType.APPLICATION_JSON)
                    .content("{}")).andExpect(status().isNotFound());
        }
    }
}
