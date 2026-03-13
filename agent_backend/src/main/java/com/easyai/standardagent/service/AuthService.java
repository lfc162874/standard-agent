package com.easyai.standardagent.service;

import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.ChangePasswordRequest;
import com.easyai.standardagent.dto.LoginRequest;
import com.easyai.standardagent.dto.RefreshTokenRequest;
import com.easyai.standardagent.dto.RegisterRequest;
import com.easyai.standardagent.vo.LoginVo;
import com.easyai.standardagent.vo.UserProfileVo;

/**
 * 登录与认证业务服务。
 */
public interface AuthService {

    /**
     * 用户登录并签发 JWT。
     */
    LoginVo login(LoginRequest request);

    /**
     * 用户注册。
     */
    UserProfileVo register(RegisterRequest request);

    /**
     * 刷新访问令牌。
     */
    LoginVo refreshToken(RefreshTokenRequest request);

    /**
     * 退出登录（撤销当前用户所有刷新令牌）。
     */
    void logout(AuthenticatedUser authenticatedUser);

    /**
     * 获取当前登录用户信息。
     */
    UserProfileVo me(AuthenticatedUser authenticatedUser);

    /**
     * 修改当前用户密码。
     */
    void changePassword(AuthenticatedUser authenticatedUser, ChangePasswordRequest request);
}
