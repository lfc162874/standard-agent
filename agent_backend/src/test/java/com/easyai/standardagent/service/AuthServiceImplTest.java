package com.easyai.standardagent.service;

import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.config.JwtTokenProvider;
import com.easyai.standardagent.domain.SysRefreshToken;
import com.easyai.standardagent.domain.SysUser;
import com.easyai.standardagent.dto.ChangePasswordRequest;
import com.easyai.standardagent.dto.LoginRequest;
import com.easyai.standardagent.dto.RefreshTokenRequest;
import com.easyai.standardagent.dto.RegisterRequest;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.repository.SysRefreshTokenRepository;
import com.easyai.standardagent.repository.SysUserRepository;
import com.easyai.standardagent.service.impl.AuthServiceImpl;
import com.easyai.standardagent.util.HashUtil;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;

/**
 * 登录认证服务单元测试。
 */
class AuthServiceImplTest {

    private final SysUserRepository sysUserRepository = Mockito.mock(SysUserRepository.class);
    private final SysRefreshTokenRepository sysRefreshTokenRepository = Mockito.mock(SysRefreshTokenRepository.class);
    private final PasswordEncoder passwordEncoder = Mockito.mock(PasswordEncoder.class);
    private final JwtTokenProvider jwtTokenProvider = Mockito.mock(JwtTokenProvider.class);
    private final AuthServiceImpl authService =
        new AuthServiceImpl(sysUserRepository, sysRefreshTokenRepository, passwordEncoder, jwtTokenProvider);

    @Test
    void shouldLoginSuccessfully() {
        SysUser user = new SysUser(1L, "admin", "encodedPwd", "管理员", "ADMIN", 1, null, null, null);
        Mockito.when(sysUserRepository.selectOne(Mockito.any())).thenReturn(user);
        Mockito.when(passwordEncoder.matches("Admin@123456", "encodedPwd")).thenReturn(true);
        Mockito.when(jwtTokenProvider.createAccessToken(1L, "admin", "ADMIN")).thenReturn("access-token");
        Mockito.when(jwtTokenProvider.getExpireSeconds()).thenReturn(7200L);
        Mockito.when(jwtTokenProvider.getRefreshExpireSeconds()).thenReturn(604800L);

        var result = authService.login(new LoginRequest("admin", "Admin@123456"));

        Assertions.assertEquals("access-token", result.getAccessToken());
        Assertions.assertNotNull(result.getRefreshToken());
        Assertions.assertEquals("admin", result.getUser().getUsername());
        Assertions.assertEquals("Bearer", result.getTokenType());
        Mockito.verify(sysRefreshTokenRepository).insert(Mockito.any(SysRefreshToken.class));
        Mockito.verify(sysUserRepository).updateById(Mockito.any(SysUser.class));
    }

    @Test
    void shouldThrowWhenPasswordMismatch() {
        SysUser user = new SysUser(1L, "admin", "encodedPwd", "管理员", "ADMIN", 1, null, null, null);
        Mockito.when(sysUserRepository.selectOne(Mockito.any())).thenReturn(user);
        Mockito.when(passwordEncoder.matches("bad-password", "encodedPwd")).thenReturn(false);

        BusinessException ex = Assertions.assertThrows(
            BusinessException.class,
            () -> authService.login(new LoginRequest("admin", "bad-password"))
        );
        Assertions.assertEquals(ErrorCode.BUSINESS_ERROR.getCode(), ex.getCode());
    }

    @Test
    void shouldRegisterSuccessfully() {
        Mockito.when(sysUserRepository.selectOne(Mockito.any())).thenReturn(null);
        Mockito.when(passwordEncoder.encode("Pass123456")).thenReturn("encoded-new");

        var result = authService.register(new RegisterRequest("new_user", "Pass123456", "新用户"));

        Assertions.assertEquals("new_user", result.getUsername());
        Assertions.assertEquals("新用户", result.getNickname());
        ArgumentCaptor<SysUser> userCaptor = ArgumentCaptor.forClass(SysUser.class);
        Mockito.verify(sysUserRepository).insert(userCaptor.capture());
        Assertions.assertEquals("USER", userCaptor.getValue().getRoleCode());
        Assertions.assertEquals(1, userCaptor.getValue().getStatus());
    }

    @Test
    void shouldThrowWhenRegisterDuplicateUsername() {
        SysUser exists = new SysUser(3L, "new_user", "pwd", "已存在", "USER", 1, null, null, null);
        Mockito.when(sysUserRepository.selectOne(Mockito.any())).thenReturn(exists);

        BusinessException ex = Assertions.assertThrows(
            BusinessException.class,
            () -> authService.register(new RegisterRequest("new_user", "Pass123456", "新用户"))
        );
        Assertions.assertEquals(ErrorCode.BUSINESS_ERROR.getCode(), ex.getCode());
    }

    @Test
    void shouldRefreshTokenSuccessfully() {
        String oldRefreshToken = "old-refresh-token";
        SysRefreshToken storedToken = new SysRefreshToken(
            10L,
            1L,
            HashUtil.sha256Hex(oldRefreshToken),
            LocalDateTime.now().plusDays(1),
            null,
            LocalDateTime.now().minusDays(1),
            LocalDateTime.now().minusDays(1)
        );
        SysUser user = new SysUser(1L, "admin", "encodedPwd", "管理员", "ADMIN", 1, null, null, null);

        Mockito.when(sysRefreshTokenRepository.selectOne(Mockito.any())).thenReturn(storedToken);
        Mockito.when(sysUserRepository.selectById(1L)).thenReturn(user);
        Mockito.when(jwtTokenProvider.createAccessToken(1L, "admin", "ADMIN")).thenReturn("new-access-token");
        Mockito.when(jwtTokenProvider.getExpireSeconds()).thenReturn(7200L);
        Mockito.when(jwtTokenProvider.getRefreshExpireSeconds()).thenReturn(604800L);

        var result = authService.refreshToken(new RefreshTokenRequest(oldRefreshToken));

        Assertions.assertEquals("new-access-token", result.getAccessToken());
        Assertions.assertNotNull(result.getRefreshToken());
        Assertions.assertNotEquals(oldRefreshToken, result.getRefreshToken());
        Mockito.verify(sysRefreshTokenRepository).update(Mockito.isNull(), Mockito.any());
        Mockito.verify(sysRefreshTokenRepository).insert(Mockito.any(SysRefreshToken.class));
    }

    @Test
    void shouldLogoutSuccessfully() {
        SysUser user = new SysUser(2L, "tom", "pwd", "Tom", "USER", 1, null, null, null);
        Mockito.when(sysUserRepository.selectById(2L)).thenReturn(user);

        authService.logout(new AuthenticatedUser(2L, "tom", "USER"));

        Mockito.verify(sysRefreshTokenRepository).update(Mockito.isNull(), Mockito.any());
    }

    @Test
    void shouldChangePasswordAndRevokeRefreshTokens() {
        SysUser user = new SysUser(2L, "tom", "old-encoded", "Tom", "USER", 1, null, null, null);
        Mockito.when(sysUserRepository.selectById(2L)).thenReturn(user);
        Mockito.when(passwordEncoder.matches("OldPass123", "old-encoded")).thenReturn(true);
        Mockito.when(passwordEncoder.encode("NewPass123")).thenReturn("new-encoded");

        authService.changePassword(
            new AuthenticatedUser(2L, "tom", "USER"),
            new ChangePasswordRequest("OldPass123", "NewPass123")
        );

        ArgumentCaptor<SysUser> userCaptor = ArgumentCaptor.forClass(SysUser.class);
        Mockito.verify(sysUserRepository).updateById(userCaptor.capture());
        Assertions.assertEquals("new-encoded", userCaptor.getValue().getPassword());
        Mockito.verify(sysRefreshTokenRepository).update(Mockito.isNull(), Mockito.any());
    }

    @Test
    void shouldReturnCurrentUserProfile() {
        SysUser user = new SysUser(2L, "tom", "encodedPwd", "Tom", "USER", 1, null, null, null);
        Mockito.when(sysUserRepository.selectById(2L)).thenReturn(user);

        var profile = authService.me(new AuthenticatedUser(2L, "tom", "USER"));

        Assertions.assertEquals(2L, profile.getId());
        Assertions.assertEquals("tom", profile.getUsername());
        Assertions.assertEquals("USER", profile.getRoleCode());
    }
}
