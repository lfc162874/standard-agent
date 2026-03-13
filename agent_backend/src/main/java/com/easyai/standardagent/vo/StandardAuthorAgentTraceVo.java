package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 标准编写智能体运行轨迹响应。
 *
 * @param id 轨迹ID
 * @param taskNo 任务号
 * @param agentKey 智能体键
 * @param agentName 智能体名称
 * @param agentType 智能体类型
 * @param sectionNo 章节号
 * @param sectionTitle 章节标题
 * @param status 状态（RUNNING/SUCCESS/FAILED）
 * @param inputSummary 输入摘要
 * @param outputSummary 输出摘要
 * @param thinkingJson 思考过程JSON（结构化轨迹）
 * @param errorMessage 错误信息
 * @param startedAt 开始时间
 * @param finishedAt 结束时间
 * @param durationMs 耗时（毫秒）
 * @param updatedAt 更新时间
 */
public record StandardAuthorAgentTraceVo(
    Long id,
    String taskNo,
    String agentKey,
    String agentName,
    String agentType,
    String sectionNo,
    String sectionTitle,
    String status,
    String inputSummary,
    String outputSummary,
    String thinkingJson,
    String errorMessage,
    LocalDateTime startedAt,
    LocalDateTime finishedAt,
    Long durationMs,
    LocalDateTime updatedAt
) {
}
