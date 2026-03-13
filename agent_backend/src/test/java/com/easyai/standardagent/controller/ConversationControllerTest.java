package com.easyai.standardagent.controller;

import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.config.JwtTokenProvider;
import com.easyai.standardagent.dto.ConversationChatRequest;
import com.easyai.standardagent.dto.ConversationCreateRequest;
import com.easyai.standardagent.service.ConversationService;
import com.easyai.standardagent.vo.ConversationChatVo;
import com.easyai.standardagent.vo.ConversationCreateVo;
import com.easyai.standardagent.vo.ConversationDetailVo;
import com.easyai.standardagent.vo.ConversationMessageVo;
import com.easyai.standardagent.vo.ConversationRelatedFileVo;
import com.easyai.standardagent.vo.ConversationSummaryVo;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 会话控制器接口测试。
 */
@WebMvcTest(controllers = ConversationController.class)
@AutoConfigureMockMvc(addFilters = false)
class ConversationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ConversationService conversationService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void shouldCreateConversation() throws Exception {
        Mockito.when(conversationService.create(
                Mockito.nullable(AuthenticatedUser.class),
                Mockito.any(ConversationCreateRequest.class)
            ))
            .thenReturn(new ConversationCreateVo(1L, "新会话", "qwen3.5-plus", LocalDateTime.now()));

        mockMvc.perform(post("/agent-backend/conversations")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ConversationCreateRequest("新会话", "qwen3.5-plus"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.id").value(1L));
    }

    @Test
    void shouldListConversations() throws Exception {
        Mockito.when(conversationService.list(Mockito.nullable(AuthenticatedUser.class)))
            .thenReturn(List.of(new ConversationSummaryVo(1L, "新会话", "qwen3.5-plus", LocalDateTime.now())));

        mockMvc.perform(get("/agent-backend/conversations"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data[0].title").value("新会话"));
    }

    @Test
    void shouldGetConversationDetail() throws Exception {
        ConversationMessageVo message = new ConversationMessageVo(
            10L,
            "user",
            "你好",
            2,
            LocalDateTime.now()
        );
        ConversationRelatedFileVo relatedFile = new ConversationRelatedFileVo(
            1001L,
            "标准A.pdf",
            "pdf",
            1024L,
            2,
            "解析成功",
            "AGENT_QUERY",
            LocalDateTime.now()
        );
        Mockito.when(conversationService.detail(Mockito.nullable(AuthenticatedUser.class), Mockito.eq(1L)))
            .thenReturn(new ConversationDetailVo(
                1L,
                "新会话",
                "qwen3.5-plus",
                LocalDateTime.now(),
                List.of(message),
                List.of(relatedFile)
            ));

        mockMvc.perform(get("/agent-backend/conversations/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.messages[0].content").value("你好"))
            .andExpect(jsonPath("$.data.files[0].fileId").value(1001L))
            .andExpect(jsonPath("$.data.files[0].fileName").value("标准A.pdf"));
    }

    @Test
    void shouldChatInConversation() throws Exception {
        Mockito.when(conversationService.chat(
                Mockito.nullable(AuthenticatedUser.class),
                Mockito.eq(1L),
                Mockito.any(ConversationChatRequest.class)
            ))
            .thenReturn(new ConversationChatVo(1L, "你好，我可以帮你。", "qwen3.5-plus", LocalDateTime.now()));

        mockMvc.perform(post("/agent-backend/conversations/1/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ConversationChatRequest("你好"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.answer").value("你好，我可以帮你。"));
    }

    @Test
    void shouldValidateConversationChatRequest() throws Exception {
        mockMvc.perform(post("/agent-backend/conversations/1/chat")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ConversationChatRequest(" "))))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false));
    }
}
