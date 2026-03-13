package com.easyai.standardagent.common.response;

import com.easyai.standardagent.common.enums.ErrorCode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 统一返回构造工具。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ApiResponses {

    private static final String SUCCESS_CODE = "0";

    /**
     * 成功返回（带数据）。
     */
    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(true, SUCCESS_CODE, "OK", data);
    }

    /**
     * 成功返回（无数据）。
     */
    public static ApiResponse<Void> success() {
        return new ApiResponse<>(true, SUCCESS_CODE, "OK", null);
    }

    /**
     * 失败返回（自定义文案）。
     */
    public static ApiResponse<Void> fail(ErrorCode errorCode, String message) {
        return new ApiResponse<>(false, errorCode.getCode(), message, null);
    }

    /**
     * 失败返回（默认文案）。
     */
    public static ApiResponse<Void> fail(ErrorCode errorCode) {
        return new ApiResponse<>(false, errorCode.getCode(), errorCode.getMessage(), null);
    }
}
