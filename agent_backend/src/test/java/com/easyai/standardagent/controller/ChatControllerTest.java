package com.easyai.standardagent.controller;

import com.easyai.standardagent.config.JwtTokenProvider;
import com.easyai.standardagent.dto.ChatAskRequest;
import com.easyai.standardagent.service.ChatService;
import com.easyai.standardagent.vo.ChatAnswerVo;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 基础问答控制器接口测试。
 */
@WebMvcTest(controllers = ChatController.class)
@AutoConfigureMockMvc(addFilters = false)
class ChatControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ChatService chatService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void shouldAskSuccessfully() throws Exception {
        Mockito.when(chatService.ask(Mockito.any(ChatAskRequest.class)))
            .thenReturn(new ChatAnswerVo("什么是ISO9001", "ISO9001 是质量管理体系标准。"));

        mockMvc.perform(post("/agent-backend/chat/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ChatAskRequest("什么是ISO9001"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.answer").value("ISO9001 是质量管理体系标准。"));
    }

    @Test
    void shouldValidateRequest() throws Exception {
        mockMvc.perform(post("/agent-backend/chat/ask")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ChatAskRequest(" "))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void shouldAskStreamSuccessfully() throws Exception {
        SseEmitter emitter = new SseEmitter(30000L);
        CompletableFuture.runAsync(() -> {
            try {
                emitter.send(SseEmitter.event().name("delta").data("ISO9001 是质量管理体系标准。"));
                emitter.complete();
            } catch (Exception ex) {
                emitter.completeWithError(ex);
            }
        });

        Mockito.when(chatService.askStream(Mockito.any(ChatAskRequest.class))).thenReturn(emitter);

        MvcResult mvcResult = mockMvc.perform(post("/agent-backend/chat/ask-stream")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ChatAskRequest("什么是ISO9001"))))
            .andExpect(request().asyncStarted())
            .andReturn();

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk())
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
            .andExpect(content().string(containsString("event:delta")))
            .andExpect(content().string(containsString("data:ISO9001")));
    }

    @Test
    void shouldValidateStreamRequest() throws Exception {
        mockMvc.perform(post("/agent-backend/chat/ask-stream")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ChatAskRequest(" "))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false));
    }
}
