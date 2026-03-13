package com.easyai.standardagent.dto;

import jakarta.validation.constraints.Size;

/**
 * 新建会话请求。
 *
 * @param title 会话标题（可选）
 * @param modelName 模型名称（可选）
 */
public record ConversationCreateRequest(
    @Size(max = 128, message = "title 长度不能超过 128")
    String title,
    @Size(max = 64, message = "modelName 长度不能超过 64")
    String modelName
) {
}

