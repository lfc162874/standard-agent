package com.easyai.standardagent.fileparse;

/**
 * 文件解析任务消息。
 *
 * @param fileId 文件ID（agent_file.id）
 * @param taskNo 任务号（用于日志追踪）
 */
public record FileParseTaskMessage(
    Long fileId,
    String taskNo
) {
}

