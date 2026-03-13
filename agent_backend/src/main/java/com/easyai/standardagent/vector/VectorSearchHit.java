package com.easyai.standardagent.vector;

/**
 * 向量检索命中项。
 *
 * @param docId 文档ID
 * @param sourceType 来源类型（META/CLAUSE）
 * @param sourceId 来源业务ID
 * @param chunkIndex 分片序号
 * @param title 标题
 * @param content 命中内容
 * @param score 相似度分数
 */
public record VectorSearchHit(
    String docId,
    String sourceType,
    String sourceId,
    Integer chunkIndex,
    String title,
    String content,
    Double score
) {
}
