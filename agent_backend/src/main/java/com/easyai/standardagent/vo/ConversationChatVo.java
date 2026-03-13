package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 会话聊天响应。
 *
 * @param conversationId 会话ID
 * @param answer 模型回答
 * @param modelName 使用模型
 * @param updateTime 更新时间
 */
public record ConversationChatVo(
    Long conversationId,
    String answer,
    String modelName,
    LocalDateTime updateTime
) {
}

