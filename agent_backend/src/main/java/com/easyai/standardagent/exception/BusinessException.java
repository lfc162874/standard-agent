package com.easyai.standardagent.exception;

import com.easyai.standardagent.common.enums.ErrorCode;
import lombok.Getter;

/**
 * 业务异常。
 * 业务代码中出现可预期错误时统一抛出该异常，避免直接抛 RuntimeException。
 */
@Getter
public class BusinessException extends RuntimeException {

    private final String code;

    /**
     * 使用错误码默认文案构建异常。
     */
    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    /**
     * 使用自定义文案构建异常。
     */
    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }
}
