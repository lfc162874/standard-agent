package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 文件解析结果摘要。
 *
 * @param parseEngine 解析引擎
 * @param pageCount 页数
 * @param parseTime 解析时间
 * @param markdownPreview Markdown 预览文本
 */
public record FileParseResultVo(
    String parseEngine,
    Integer pageCount,
    LocalDateTime parseTime,
    String markdownPreview
) {
}

