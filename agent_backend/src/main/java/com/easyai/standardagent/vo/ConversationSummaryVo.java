package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 会话列表项响应。
 *
 * @param id 会话ID
 * @param title 会话标题
 * @param modelName 模型名称
 * @param updateTime 更新时间
 */
public record ConversationSummaryVo(
    Long id,
    String title,
    String modelName,
    LocalDateTime updateTime
) {
}

