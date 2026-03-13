package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 标准编写导出结果。
 *
 * @param taskNo 任务号
 * @param fileName 文件名
 * @param ossUrl 文件OSS地址
 * @param fileSize 文件大小
 * @param status 导出状态
 * @param errorMessage 错误信息
 * @param updatedAt 更新时间
 */
public record StandardAuthorExportVo(
    String taskNo,
    String fileName,
    String ossUrl,
    Long fileSize,
    String status,
    String errorMessage,
    LocalDateTime updatedAt
) {
}
