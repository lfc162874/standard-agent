package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 会话聊天请求。
 *
 * @param message 用户消息内容
 */
public record ConversationChatRequest(
    @NotBlank(message = "message 不能为空")
    @Size(max = 4000, message = "message 长度不能超过 4000")
    String message
) {
}

