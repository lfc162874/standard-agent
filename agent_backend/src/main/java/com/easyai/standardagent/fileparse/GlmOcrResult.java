package com.easyai.standardagent.fileparse;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * GLM OCR 解析结果抽象。
 *
 * @param taskId OCR 任务ID（第三方返回）
 * @param rawJson 原始 JSON 字符串
 * @param root 原始 JSON 根节点
 * @param markdownContent Markdown 文本内容
 * @param plainContent 纯文本内容
 * @param pageCount 页数（尽力解析）
 */
public record GlmOcrResult(
    String taskId,
    String rawJson,
    JsonNode root,
    String markdownContent,
    String plainContent,
    Integer pageCount
) {
}

