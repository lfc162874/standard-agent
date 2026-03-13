package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 标准编写任务详情。
 *
 * @param taskNo 任务号
 * @param topic 标准主题
 * @param industry 行业
 * @param standardType 标准类型
 * @param mode 运行模式
 * @param status 任务状态
 * @param currentNode 当前节点
 * @param progressPercent 进度百分比
 * @param errorMessage 错误信息
 * @param startedAt 开始时间
 * @param finishedAt 完成时间
 * @param createdAt 创建时间
 * @param updatedAt 更新时间
 */
public record StandardAuthorTaskDetailVo(
    String taskNo,
    String topic,
    String industry,
    String standardType,
    String mode,
    String status,
    String currentNode,
    Integer progressPercent,
    String errorMessage,
    LocalDateTime startedAt,
    LocalDateTime finishedAt,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {
}
