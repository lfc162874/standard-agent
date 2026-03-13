package com.easyai.standardagent.vector;

import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import org.springframework.util.StringUtils;

/**
 * 向量构建模式。
 */
public enum VectorBuildMode {
    FULL,
    INCREMENTAL;

    public static VectorBuildMode from(String value) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "buildMode 不能为空");
        }
        for (VectorBuildMode mode : values()) {
            if (mode.name().equalsIgnoreCase(value.trim())) {
                return mode;
            }
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的 buildMode: " + value);
    }
}
