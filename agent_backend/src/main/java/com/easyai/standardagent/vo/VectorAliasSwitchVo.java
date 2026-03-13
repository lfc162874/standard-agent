package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 向量别名切换响应。
 */
public record VectorAliasSwitchVo(
    String indexType,
    String aliasName,
    String currentIndexName,
    LocalDateTime switchedAt
) {
}
