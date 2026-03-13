package com.easyai.standardagent.config;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 令牌生成与解析组件。
 */
@Component
@RequiredArgsConstructor
public class JwtTokenProvider {

    private final JwtProperties jwtProperties;

    /**
     * 生成访问令牌。
     */
    public String createAccessToken(Long userId, String username, String roleCode) {
        Instant now = Instant.now();
        Instant expiredAt = now.plusSeconds(jwtProperties.getExpireSeconds());
        return Jwts.builder()
            .subject(username)
            .claim("uid", userId)
            .claim("role", roleCode)
            .claim("tokenType", "access")
            .id(UUID.randomUUID().toString())
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiredAt))
            .signWith(getSigningKey())
            .compact();
    }

    /**
     * 校验令牌格式和签名。
     */
    public boolean validateToken(String token) {
        try {
            Claims claims = parseClaims(token);
            return claims.getExpiration().after(new Date());
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }

    /**
     * 校验访问令牌（包含 tokenType=access）。
     */
    public boolean validateAccessToken(String token) {
        if (!validateToken(token)) {
            return false;
        }
        Claims claims = parseClaims(token);
        String tokenType = claims.get("tokenType", String.class);
        return "access".equals(tokenType);
    }

    /**
     * 解析令牌载荷。
     */
    public Claims parseClaims(String token) {
        return Jwts.parser()
            .verifyWith(getSigningKey())
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }

    /**
     * 返回令牌有效期（秒）。
     */
    public Long getExpireSeconds() {
        return jwtProperties.getExpireSeconds();
    }

    /**
     * 返回刷新令牌有效期（秒）。
     */
    public Long getRefreshExpireSeconds() {
        return jwtProperties.getRefreshExpireSeconds();
    }

    private SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8));
    }
}
