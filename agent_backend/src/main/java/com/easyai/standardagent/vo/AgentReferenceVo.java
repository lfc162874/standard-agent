package com.easyai.standardagent.vo;

/**
 * Agent 问答证据引用。
 *
 * @param fileId 文件ID
 * @param fileName 文件名
 * @param pageNo 页码
 * @param chunkId 分片ID
 * @param score 相似度分数
 * @param content 证据内容
 */
public record AgentReferenceVo(
    Long fileId,
    String fileName,
    Integer pageNo,
    String chunkId,
    Double score,
    String content
) {
}
