package com.easyai.standardagent.controller;

import com.easyai.standardagent.config.JwtTokenProvider;
import com.easyai.standardagent.service.VectorMaintenanceService;
import com.easyai.standardagent.vo.VectorBuildStartVo;
import com.easyai.standardagent.vo.VectorBuildTaskVo;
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
 * 向量维护控制层测试。
 */
@WebMvcTest(controllers = VectorMaintenanceController.class)
@AutoConfigureMockMvc(addFilters = false)
class VectorMaintenanceControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private VectorMaintenanceService vectorMaintenanceService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void shouldStartBuildTaskSuccessfully() throws Exception {
        Mockito.when(vectorMaintenanceService.startBuild(Mockito.any(), Mockito.any()))
            .thenReturn(new VectorBuildStartVo(
                "META_FULL_TASK_001",
                "PENDING",
                "standard_meta_index_v1",
                LocalDateTime.of(2026, 3, 4, 22, 30, 0)
            ));

        String payload = """
            {
              "indexType": "META",
              "buildMode": "FULL",
              "autoSwitchAlias": true
            }
            """;

        mockMvc.perform(post("/agent-backend/vector/tasks/build")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.taskNo").value("META_FULL_TASK_001"))
            .andExpect(jsonPath("$.data.targetIndexName").value("standard_meta_index_v1"));
    }

    @Test
    void shouldValidateBuildRequest() throws Exception {
        String payload = """
            {
              "indexType": "",
              "buildMode": ""
            }
            """;

        mockMvc.perform(post("/agent-backend/vector/tasks/build")
                .contentType(MediaType.APPLICATION_JSON)
                .content(payload))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void shouldListBuildTasksSuccessfully() throws Exception {
        Mockito.when(vectorMaintenanceService.listTasks(Mockito.any(), Mockito.eq("META")))
            .thenReturn(List.of(new VectorBuildTaskVo(
                "META_FULL_TASK_001",
                "META",
                "FULL",
                "standard_meta_index_v1",
                "SUCCESS",
                10L,
                10L,
                0L,
                100,
                LocalDateTime.of(2026, 3, 4, 22, 30, 0),
                LocalDateTime.of(2026, 3, 4, 22, 31, 0),
                null,
                LocalDateTime.of(2026, 3, 4, 22, 30, 0)
            )));

        mockMvc.perform(get("/agent-backend/vector/tasks")
                .param("indexType", "META"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data[0].taskNo").value("META_FULL_TASK_001"))
            .andExpect(jsonPath("$.data[0].status").value("SUCCESS"));
    }
}
