package com.easyai.standardagent.vector;

import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import org.springframework.util.StringUtils;

/**
 * 向量索引类型。
 */
public enum VectorIndexType {
    META,
    CLAUSE;

    public static VectorIndexType from(String value) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "indexType 不能为空");
        }
        for (VectorIndexType indexType : values()) {
            if (indexType.name().equalsIgnoreCase(value.trim())) {
                return indexType;
            }
        }
        throw new BusinessException(ErrorCode.BAD_REQUEST, "不支持的 indexType: " + value);
    }
}
