package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 文件解析元数据详情。
 *
 * @param fileId 文件ID
 * @param parseEngine 解析引擎
 * @param pageCount 页数
 * @param parseTime 解析时间
 * @param markdownContent Markdown 内容
 * @param parseJsonPreview OCR 原始JSON预览
 * @param contentBlockCount 结构化内容块数量
 * @param vectorChunkCount 向量分块数量
 */
public record FileMetadataVo(
    Long fileId,
    String parseEngine,
    Integer pageCount,
    LocalDateTime parseTime,
    String markdownContent,
    String parseJsonPreview,
    Long contentBlockCount,
    Long vectorChunkCount
) {
}
