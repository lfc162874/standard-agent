package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 向量构建任务详情。
 */
public record VectorBuildTaskVo(
    String taskNo,
    String indexType,
    String buildMode,
    String targetIndexName,
    String status,
    Long totalCount,
    Long successCount,
    Long failCount,
    Integer progressPercent,
    LocalDateTime startedAt,
    LocalDateTime finishedAt,
    String lastError,
    LocalDateTime createdAt
) {
}
