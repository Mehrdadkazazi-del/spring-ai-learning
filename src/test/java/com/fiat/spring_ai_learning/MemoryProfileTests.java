package com.fiat.spring_ai_learning;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.ai.model.chat=none", "spring.ai.chat.client.enabled=false"})
@ActiveProfiles("openai")
class MemoryProfileTests {

    @Autowired private WebApplicationContext context;

    @Test
    void memoryRoutesAreUnavailableWithoutDev() throws Exception {
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();
        String history = "/api/v1/ai/memory/history/conversation-A";
        mvc.perform(get(history)).andExpect(status().isNotFound());
        mvc.perform(delete(history)).andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/ai/memory/chat").contentType(MediaType.APPLICATION_JSON)
                .content("{\"conversationId\":\"conversation-A\",\"message\":\"Question?\"}"))
                .andExpect(status().isNotFound());
    }
}
