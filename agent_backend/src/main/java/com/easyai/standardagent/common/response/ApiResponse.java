package com.easyai.standardagent.common.response;

import lombok.Getter;
import lombok.Setter;

import java.time.OffsetDateTime;

/**
 * 统一接口返回模型。
 *
 * @param <T> 业务数据类型
 */
@Getter
@Setter
public class ApiResponse<T> {

    private boolean success;
    private String code;
    private String message;
    private T data;
    private OffsetDateTime timestamp = OffsetDateTime.now();

    /**
     * 完整构造，用于统一成功/失败返回。
     */
    public ApiResponse(boolean success, String code, String message, T data) {
        this.success = success;
        this.code = code;
        this.message = message;
        this.data = data;
        this.timestamp = OffsetDateTime.now();
    }
}
