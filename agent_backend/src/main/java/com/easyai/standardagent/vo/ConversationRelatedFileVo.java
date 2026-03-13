package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 会话中涉及到的文件信息。
 *
 * @param fileId 文件ID
 * @param fileName 文件名
 * @param fileType 文件类型
 * @param fileSize 文件大小（字节）
 * @param parseStatus 文件解析状态编码
 * @param parseStatusName 文件解析状态名称
 * @param bindSource 关联来源
 * @param bindTime 关联时间（最近一次）
 */
public record ConversationRelatedFileVo(
    Long fileId,
    String fileName,
    String fileType,
    Long fileSize,
    Integer parseStatus,
    String parseStatusName,
    String bindSource,
    LocalDateTime bindTime
) {
}
