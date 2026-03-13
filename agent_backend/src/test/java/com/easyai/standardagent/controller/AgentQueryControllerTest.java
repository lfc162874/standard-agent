package com.easyai.standardagent.controller;

import com.easyai.standardagent.config.JwtTokenProvider;
import com.easyai.standardagent.dto.AgentQueryStreamRequest;
import com.easyai.standardagent.service.AgentQueryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.concurrent.CompletableFuture;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Agent 多PDF流式问答控制器测试。
 */
@WebMvcTest(controllers = AgentQueryController.class)
@AutoConfigureMockMvc(addFilters = false)
class AgentQueryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AgentQueryService agentQueryService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void shouldQueryStreamSuccessfully() throws Exception {
        SseEmitter emitter = new SseEmitter(30000L);
        CompletableFuture.runAsync(() -> {
            try {
                emitter.send(SseEmitter.event().name("intent").data("QA"));
                emitter.send(SseEmitter.event().name("delta").data("这是回答"));
                emitter.complete();
            } catch (Exception ex) {
                emitter.completeWithError(ex);
            }
        });
        Mockito.when(agentQueryService.queryStream(Mockito.any(), Mockito.any())).thenReturn(emitter);

        AgentQueryStreamRequest requestBody = new AgentQueryStreamRequest(
            "请总结这个文件",
            null,
            null,
            null,
            8
        );

        MvcResult mvcResult = mockMvc.perform(post("/agent-backend/agent/query-stream")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(requestBody)))
            .andExpect(request().asyncStarted())
            .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
            .andExpect(content().string(containsString("event:intent")))
            .andExpect(content().string(containsString("event:delta")));
    }

    @Test
    void shouldValidateQueryStreamRequest() throws Exception {
        AgentQueryStreamRequest requestBody = new AgentQueryStreamRequest(
            " ",
            null,
            null,
            null,
            8
        );

        mockMvc.perform(post("/agent-backend/agent/query-stream")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(requestBody)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false));
    }
}
