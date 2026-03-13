package com.easyai.standardagent.common.enums;

import lombok.Getter;

/**
 * 统一错误码定义。
 */
@Getter
public enum ErrorCode {
    BAD_REQUEST("400", "请求参数错误"),
    UNAUTHORIZED("401", "未认证或认证已失效"),
    FORBIDDEN("403", "无访问权限"),
    BUSINESS_ERROR("1000", "业务处理失败"),
    SYSTEM_ERROR("500", "系统异常");

    private final String code;
    private final String message;

    ErrorCode(String code, String message) {
        this.code = code;
        this.message = message;
    }
}
