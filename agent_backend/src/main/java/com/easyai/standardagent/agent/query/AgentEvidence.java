package com.easyai.standardagent.agent.query;

/**
 * Agent 检索证据。
 *
 * @param fileId 文件ID
 * @param fileName 文件名
 * @param pageNo 页码
 * @param chunkId 分片ID
 * @param score 相似度得分
 * @param content 证据内容
 */
public record AgentEvidence(
    Long fileId,
    String fileName,
    Integer pageNo,
    String chunkId,
    Double score,
    String content
) {
}
