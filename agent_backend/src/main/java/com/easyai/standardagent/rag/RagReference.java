package com.easyai.standardagent.rag;

/**
 * RAG 引用信息（可追溯依据）。
 * <p>
 * 用于在前端展示“回答依据来自哪些标准/条款”，满足可解释与可追溯要求。
 * </p>
 *
 * @param standard 标准编号或标准名称（优先使用业务字段，缺失时回退标题）
 * @param clause 条款编号（元数据命中可为空）
 * @param text 命中内容摘要（已按配置截断）
 * @param sourceType 来源类型（META/CLAUSE）
 * @param sourceId 来源业务ID（用于后续定位原始记录）
 * @param score 相似度分数（用于排序展示或置信度提示）
 */
public record RagReference(
    String standard,
    String clause,
    String text,
    String sourceType,
    String sourceId,
    Double score
) {
}
