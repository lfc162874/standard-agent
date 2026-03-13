package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 向量索引版本信息。
 */
public record VectorIndexVersionVo(
    String indexType,
    String indexName,
    String aliasName,
    Integer versionNo,
    String status,
    Integer isCurrent,
    Long docCount,
    LocalDateTime switchedAt,
    LocalDateTime createdAt
) {
}
