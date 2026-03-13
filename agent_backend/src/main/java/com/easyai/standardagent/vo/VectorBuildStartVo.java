package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 向量构建任务提交响应。
 *
 * @param taskNo 任务编号
 * @param status 任务状态
 * @param targetIndexName 目标索引名称
 * @param submittedAt 提交时间
 */
public record VectorBuildStartVo(
    String taskNo,
    String status,
    String targetIndexName,
    LocalDateTime submittedAt
) {
}
