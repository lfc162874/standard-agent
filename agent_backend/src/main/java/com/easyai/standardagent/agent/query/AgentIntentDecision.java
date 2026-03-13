package com.easyai.standardagent.agent.query;

/**
 * 意图决策结果。
 *
 * @param intent 意图类型
 * @param source 判定来源（RULE/LLM/FALLBACK）
 * @param reason 判定原因
 */
public record AgentIntentDecision(
    AgentIntent intent,
    String source,
    String reason
) {
}
