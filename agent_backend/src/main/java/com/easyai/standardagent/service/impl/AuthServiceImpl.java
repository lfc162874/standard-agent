package com.easyai.standardagent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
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
import com.easyai.standardagent.service.AuthService;
import com.easyai.standardagent.util.HashUtil;
import com.easyai.standardagent.vo.LoginVo;
import com.easyai.standardagent.vo.UserProfileVo;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;

/**
 * 登录与认证业务实现。
 */
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final SysUserRepository sysUserRepository;
    private final SysRefreshTokenRepository sysRefreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    @Override
    @Transactional
    public LoginVo login(LoginRequest request) {
        SysUser user = getByUsername(request.getUsername());
        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "用户名或密码错误");
        }
        ensureUserEnabled(user);

        updateLastLoginAt(user);
        return issueLoginTokens(user);
    }

    @Override
    @Transactional
    public UserProfileVo register(RegisterRequest request) {
        String username = request.getUsername().trim();
        if (getByUsername(username) != null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "用户名已存在");
        }
        validatePasswordStrength(request.getPassword());

        LocalDateTime now = LocalDateTime.now();
        SysUser user = new SysUser();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setNickname(request.getNickname().trim());
        user.setRoleCode("USER");
        user.setStatus(1);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        sysUserRepository.insert(user);
        return toUserProfile(user);
    }

    @Override
    @Transactional
    public LoginVo refreshToken(RefreshTokenRequest request) {
        String tokenHash = HashUtil.sha256Hex(request.getRefreshToken());
        SysRefreshToken refreshToken = sysRefreshTokenRepository.selectOne(
            new QueryWrapper<SysRefreshToken>()
                .eq("token_hash", tokenHash)
                .isNull("revoked_at")
        );
        if (refreshToken == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "refresh token 无效");
        }
        if (refreshToken.getExpiresAt().isBefore(LocalDateTime.now())) {
            revokeRefreshToken(refreshToken.getId());
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "refresh token 已过期");
        }

        SysUser user = sysUserRepository.selectById(refreshToken.getUserId());
        if (user == null) {
            revokeRefreshToken(refreshToken.getId());
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户不存在");
        }
        ensureUserEnabled(user);

        // 旋转刷新令牌，防止重放攻击。
        revokeRefreshToken(refreshToken.getId());
        return issueLoginTokens(user);
    }

    @Override
    @Transactional
    public void logout(AuthenticatedUser authenticatedUser) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        ensureUserEnabled(user);

        LocalDateTime now = LocalDateTime.now();
        sysRefreshTokenRepository.update(
            null,
            new UpdateWrapper<SysRefreshToken>()
                .eq("user_id", user.getId())
                .isNull("revoked_at")
                .set("revoked_at", now)
                .set("updated_at", now)
        );
    }

    @Override
    @Transactional(readOnly = true)
    public UserProfileVo me(AuthenticatedUser authenticatedUser) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        return toUserProfile(user);
    }

    @Override
    @Transactional
    public void changePassword(AuthenticatedUser authenticatedUser, ChangePasswordRequest request) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        if (!passwordEncoder.matches(request.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "旧密码不正确");
        }
        validatePasswordStrength(request.getNewPassword());

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setUpdatedAt(LocalDateTime.now());
        sysUserRepository.updateById(user);

        // 修改密码后撤销当前用户所有 refresh token，强制重新登录。
        logout(authenticatedUser);
    }

    private LoginVo issueLoginTokens(SysUser user) {
        String accessToken = jwtTokenProvider.createAccessToken(user.getId(), user.getUsername(), user.getRoleCode());
        String refreshTokenRaw = generateRefreshToken();

        LocalDateTime now = LocalDateTime.now();
        SysRefreshToken refreshToken = new SysRefreshToken();
        refreshToken.setUserId(user.getId());
        refreshToken.setTokenHash(HashUtil.sha256Hex(refreshTokenRaw));
        refreshToken.setExpiresAt(now.plusSeconds(jwtTokenProvider.getRefreshExpireSeconds()));
        refreshToken.setCreatedAt(now);
        refreshToken.setUpdatedAt(now);
        sysRefreshTokenRepository.insert(refreshToken);

        return LoginVo.builder()
            .accessToken(accessToken)
            .refreshToken(refreshTokenRaw)
            .tokenType("Bearer")
            .expiresIn(jwtTokenProvider.getExpireSeconds())
            .refreshExpiresIn(jwtTokenProvider.getRefreshExpireSeconds())
            .user(toUserProfile(user))
            .build();
    }

    private void updateLastLoginAt(SysUser user) {
        user.setLastLoginAt(LocalDateTime.now());
        user.setUpdatedAt(LocalDateTime.now());
        sysUserRepository.updateById(user);
    }

    private SysUser getByUsername(String username) {
        return sysUserRepository.selectOne(
            new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username.trim())
        );
    }

    private SysUser requireAuthenticatedUser(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null || authenticatedUser.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        SysUser user = sysUserRepository.selectById(authenticatedUser.getUserId());
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户不存在");
        }
        ensureUserEnabled(user);
        return user;
    }

    private void ensureUserEnabled(SysUser user) {
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "用户已禁用");
        }
    }

    private UserProfileVo toUserProfile(SysUser user) {
        return UserProfileVo.builder()
            .id(user.getId())
            .username(user.getUsername())
            .nickname(user.getNickname())
            .roleCode(user.getRoleCode())
            .build();
    }

    private void validatePasswordStrength(String password) {
        if (!password.matches("^(?=.*[A-Za-z])(?=.*\\d).{8,32}$")) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "密码必须为8-32位，且包含字母和数字");
        }
    }

    private String generateRefreshToken() {
        byte[] randomBytes = new byte[48];
        SECURE_RANDOM.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    private void revokeRefreshToken(Long refreshTokenId) {
        LocalDateTime now = LocalDateTime.now();
        sysRefreshTokenRepository.update(
            null,
            new UpdateWrapper<SysRefreshToken>()
                .eq("id", refreshTokenId)
                .isNull("revoked_at")
                .set("revoked_at", now)
                .set("updated_at", now)
        );
    }
}
