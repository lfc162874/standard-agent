package com.easyai.standardagent.agent.query;

/**
 * Tool 调用结果。
 *
 * @param data 业务数据
 * @param trace 调用轨迹
 */
public record AgentToolResult<T>(
    T data,
    AgentToolTrace trace
) {
}
