package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 文件上传返回模型。
 *
 * @param fileId 文件ID
 * @param fileName 文件名
 * @param fileType 文件类型
 * @param fileSize 文件大小（字节）
 * @param ossUrl 存储地址
 * @param parseStatus 解析状态（0未解析/1解析中/2成功/3失败）
 * @param parseTaskNo 解析任务号
 * @param uploadTime 上传时间
 */
public record FileUploadVo(
    Long fileId,
    String fileName,
    String fileType,
    Long fileSize,
    String ossUrl,
    Integer parseStatus,
    String parseTaskNo,
    LocalDateTime uploadTime
) {
}

