package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 文件详情模型。
 *
 * @param fileId 文件ID
 * @param fileName 文件名
 * @param fileType 文件类型
 * @param fileSize 文件大小
 * @param ossUrl 存储地址
 * @param parseStatus 解析状态
 * @param parseStatusName 解析状态名称
 * @param vectorStatus 向量状态编码
 * @param vectorStatusName 向量状态名称
 * @param vectorChunkCount 向量分块数量
 * @param contentBlockCount 结构化内容块数量
 * @param parseTaskNo 任务号
 * @param parseError 解析错误信息
 * @param uploadTime 上传时间
 * @param parsedAt 完成解析时间
 * @param parseResult 解析结果摘要
 */
public record FileInfoVo(
    Long fileId,
    String fileName,
    String fileType,
    Long fileSize,
    String ossUrl,
    Integer parseStatus,
    String parseStatusName,
    String vectorStatus,
    String vectorStatusName,
    Long vectorChunkCount,
    Long contentBlockCount,
    String parseTaskNo,
    String parseError,
    LocalDateTime uploadTime,
    LocalDateTime parsedAt,
    FileParseResultVo parseResult
) {
}
