package com.easyai.standardagent.controller;

import com.easyai.standardagent.config.JwtTokenProvider;
import com.easyai.standardagent.dto.ChangePasswordRequest;
import com.easyai.standardagent.dto.LoginRequest;
import com.easyai.standardagent.dto.RefreshTokenRequest;
import com.easyai.standardagent.dto.RegisterRequest;
import com.easyai.standardagent.service.AuthService;
import com.easyai.standardagent.vo.LoginVo;
import com.easyai.standardagent.vo.UserProfileVo;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证控制器接口测试。
 */
@WebMvcTest(controllers = AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private JwtTokenProvider jwtTokenProvider;

    @Test
    void shouldLogin() throws Exception {
        LoginVo loginVo = LoginVo.builder()
            .accessToken("access-token")
            .refreshToken("refresh-token")
            .tokenType("Bearer")
            .expiresIn(7200L)
            .refreshExpiresIn(604800L)
            .user(UserProfileVo.builder().id(1L).username("admin").nickname("管理员").roleCode("ADMIN").build())
            .build();
        Mockito.when(authService.login(Mockito.any(LoginRequest.class))).thenReturn(loginVo);

        mockMvc.perform(post("/agent-backend/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest("admin", "Admin@123456"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.accessToken").value("access-token"));
    }

    @Test
    void shouldRegister() throws Exception {
        UserProfileVo profile = UserProfileVo.builder()
            .id(10L)
            .username("demo_user")
            .nickname("演示用户")
            .roleCode("USER")
            .build();
        Mockito.when(authService.register(Mockito.any(RegisterRequest.class))).thenReturn(profile);

        mockMvc.perform(post("/agent-backend/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RegisterRequest("demo_user", "Pass123456", "演示用户"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.username").value("demo_user"));
    }

    @Test
    void shouldRefreshToken() throws Exception {
        LoginVo loginVo = LoginVo.builder()
            .accessToken("new-access-token")
            .refreshToken("new-refresh-token")
            .tokenType("Bearer")
            .expiresIn(7200L)
            .refreshExpiresIn(604800L)
            .user(UserProfileVo.builder().id(1L).username("admin").nickname("管理员").roleCode("ADMIN").build())
            .build();
        Mockito.when(authService.refreshToken(Mockito.any(RefreshTokenRequest.class))).thenReturn(loginVo);

        mockMvc.perform(post("/agent-backend/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new RefreshTokenRequest("refresh-token"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.accessToken").value("new-access-token"));
    }

    @Test
    void shouldLogout() throws Exception {
        mockMvc.perform(post("/agent-backend/auth/logout"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true));

        Mockito.verify(authService).logout(Mockito.isNull());
    }

    @Test
    void shouldChangePassword() throws Exception {
        mockMvc.perform(post("/agent-backend/auth/change-password")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new ChangePasswordRequest("OldPass123", "NewPass123"))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true));

        Mockito.verify(authService).changePassword(Mockito.isNull(), Mockito.any(ChangePasswordRequest.class));
    }

    @Test
    void shouldGetCurrentUser() throws Exception {
        UserProfileVo profile = UserProfileVo.builder()
            .id(1L)
            .username("admin")
            .nickname("管理员")
            .roleCode("ADMIN")
            .build();
        Mockito.when(authService.me(Mockito.isNull())).thenReturn(profile);

        mockMvc.perform(get("/agent-backend/auth/me"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.success").value(true))
            .andExpect(jsonPath("$.data.username").value("admin"));
    }
}
