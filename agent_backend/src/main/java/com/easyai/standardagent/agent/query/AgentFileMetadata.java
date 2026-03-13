package com.easyai.standardagent.agent.query;

import java.time.LocalDateTime;

/**
 * 文件解析元数据。
 *
 * @param fileId 文件ID
 * @param fileName 文件名
 * @param parseEngine 解析引擎
 * @param pageCount 页数
 * @param parseTime 解析时间
 */
public record AgentFileMetadata(
    Long fileId,
    String fileName,
    String parseEngine,
    Integer pageCount,
    LocalDateTime parseTime
) {
}
