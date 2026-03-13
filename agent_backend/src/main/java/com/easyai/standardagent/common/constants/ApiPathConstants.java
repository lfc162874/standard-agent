package com.easyai.standardagent.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 接口路径常量。
 * 统一维护全局前缀，避免在 Controller 中重复硬编码。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApiPathConstants {

    /**
     * 当前接口统一前缀。
     */
    public static final String API_PREFIX = "/agent-backend";
}
