package com.easyai.standardagent.config;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 已认证用户上下文。
 */
@Getter
@AllArgsConstructor
public class AuthenticatedUser {

    private final Long userId;

    private final String username;

    private final String roleCode;
}
