package com.easyai.standardagent.controller;

import com.easyai.standardagent.config.JwtTokenProvider;
import com.easyai.standardagent.dto.ClauseSearchRequest;
import com.easyai.standardagent.dto.ImplementationRequest;
import com.easyai.standardagent.dto.StandardDiffRequest;
import com.easyai.standardagent.service.ClauseService;
import com.easyai.standardagent.service.ImplementationService;
import com.easyai.standardagent.service.StandardService;
import com.easyai.standardagent.vo.ClauseVo;
import com.easyai.standardagent.vo.ImplementationVo;
import com.easyai.standardagent.vo.StandardDiffVo;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 控制层接口测试。
 */
@WebMvcTest(controllers = {
    HealthController.class,
    ClauseController.class,
    StandardController.class,
    ImplementationController.class
})
@AutoConfigureMockMvc(addFilters = false)
class ApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private ClauseService clauseService;

    @MockitoBean
    private StandardService standardService;

    @MockitoBean
    private ImplementationService implementationService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void shouldReturnHealth() throws Exception {
        mockMvc.perform(get("/agent-backend/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.status").value("UP"));
    }

    @Test
    void shouldReturnClauseById() throws Exception {
        Mockito.when(clauseService.getById(1L))
            .thenReturn(new ClauseVo(1L, "条款1", "内容1"));

        mockMvc.perform(get("/agent-backend/clauses/1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.id").value(1));
    }

    @Test
    void shouldValidateClauseSearchRequest() throws Exception {
        ClauseSearchRequest request = new ClauseSearchRequest(" ");

        mockMvc.perform(post("/agent-backend/clauses/search")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void shouldSearchClauses() throws Exception {
        ClauseSearchRequest request = new ClauseSearchRequest("质量");
        Mockito.when(clauseService.search(request))
            .thenReturn(List.of(new ClauseVo(1L, "质量条款", "内容")));

        mockMvc.perform(post("/agent-backend/clauses/search")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data[0].title").value("质量条款"));
    }

    @Test
    void shouldDiffStandards() throws Exception {
        StandardDiffRequest request = new StandardDiffRequest("A", "B");
        Mockito.when(standardService.diff(request))
            .thenReturn(new StandardDiffVo("summary", "detail"));

        mockMvc.perform(post("/agent-backend/standards/diff")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.summary").value("summary"));
    }

    @Test
    void shouldGenerateImplementationSuggestion() throws Exception {
        ImplementationRequest request = new ImplementationRequest("草案内容");
        Mockito.when(implementationService.generate(request))
            .thenReturn(new ImplementationVo("实施建议"));

        mockMvc.perform(post("/agent-backend/implementation")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.suggestion").value("实施建议"));
    }
}
