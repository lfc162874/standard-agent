package com.easyai.standardagent.agent.query;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Tool 轨迹信息。
 *
 * @param tool Tool 名称
 * @param status 调用状态
 * @param durationMs 耗时（毫秒）
 * @param request 入参摘要
 * @param result 出参摘要
 * @param degradeReason 降级原因
 * @param errorMessage 错误信息（脱敏）
 * @param executedAt 执行时间
 */
public record AgentToolTrace(
    String tool,
    AgentToolStatus status,
    long durationMs,
    Map<String, Object> request,
    Map<String, Object> result,
    String degradeReason,
    String errorMessage,
    LocalDateTime executedAt
) {
}
