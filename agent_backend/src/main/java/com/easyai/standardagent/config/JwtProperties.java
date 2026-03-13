package com.easyai.standardagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * JWT 配置项。
 */
@Data
@Component
@ConfigurationProperties(prefix = "security.jwt")
public class JwtProperties {

    /**
     * JWT 签名密钥，生产环境必须替换。
     */
    private String secret;

    /**
     * 访问令牌有效期（秒）。
     */
    private Long expireSeconds = 7200L;

    /**
     * 刷新令牌有效期（秒）。
     */
    private Long refreshExpireSeconds = 604800L;
}
