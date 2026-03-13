package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 新建会话响应。
 *
 * @param id 会话ID
 * @param title 会话标题
 * @param modelName 模型名称
 * @param createTime 创建时间
 */
public record ConversationCreateVo(
    Long id,
    String title,
    String modelName,
    LocalDateTime createTime
) {
}

