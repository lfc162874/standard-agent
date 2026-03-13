package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.ChangePasswordRequest;
import com.easyai.standardagent.dto.LoginRequest;
import com.easyai.standardagent.dto.RefreshTokenRequest;
import com.easyai.standardagent.dto.RegisterRequest;
import com.easyai.standardagent.service.AuthService;
import com.easyai.standardagent.vo.LoginVo;
import com.easyai.standardagent.vo.UserProfileVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/auth")
public class AuthController {

    private final AuthService authService;

    /**
     * 用户登录，返回访问令牌。
     */
    @PostMapping("/login")
    public ApiResponse<LoginVo> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponses.success(authService.login(request));
    }

    /**
     * 用户注册。
     */
    @PostMapping("/register")
    public ApiResponse<UserProfileVo> register(@Valid @RequestBody RegisterRequest request) {
        return ApiResponses.success(authService.register(request));
    }

    /**
     * 刷新令牌，返回新的访问令牌与刷新令牌。
     */
    @PostMapping("/refresh")
    public ApiResponse<LoginVo> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        return ApiResponses.success(authService.refreshToken(request));
    }

    /**
     * 退出登录，撤销当前用户所有刷新令牌。
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        authService.logout(authenticatedUser);
        return ApiResponses.success();
    }

    /**
     * 修改当前用户密码。
     */
    @PostMapping("/change-password")
    public ApiResponse<Void> changePassword(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody ChangePasswordRequest request
    ) {
        authService.changePassword(authenticatedUser, request);
        return ApiResponses.success();
    }

    /**
     * 获取当前登录用户信息。
     */
    @GetMapping("/me")
    public ApiResponse<UserProfileVo> me(@AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ApiResponses.success(authService.me(authenticatedUser));
    }
}
