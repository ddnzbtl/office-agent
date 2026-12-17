package com.example.officeagent.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 验证课堂实验接口：返回 SSE、含命名事件，不依赖大模型。
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.ai.dashscope.api-key=test-key-not-used",
        "office-agent.security.enabled=false",
        "office-agent.seed.sales-months=1",
        "office-agent.seed.orders-per-month=2"
})
class SseLabControllerTest {

    @MockBean
    private ChatModel chatModel;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void countdown_shouldEmitNamedSseEvents() throws Exception {
        MvcResult mvcResult = mockMvc.perform(get("/api/learn/sse/countdown").param("seconds", "1"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM));

        String body = mvcResult.getResponse().getContentAsString();
        assertThat(body).contains("event:status").contains("event:tick").contains("event:done");
    }

    @Test
    void agentMimic_shouldIncludePlanStepToken() throws Exception {
        MvcResult mvcResult = mockMvc.perform(get("/api/learn/sse/agent-mimic"))
                .andExpect(request().asyncStarted())
                .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
                .andExpect(status().isOk());

        String body = mvcResult.getResponse().getContentAsString();
        assertThat(body)
                .contains("event:plan")
                .contains("event:step")
                .contains("event:token")
                .contains("event:done");
    }

    @Test
    void syncWait_shouldReturnJsonOnce() throws Exception {
        mockMvc.perform(get("/api/learn/sse/sync-wait").param("seconds", "1"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("干完了才一次性返回")));
    }
}
