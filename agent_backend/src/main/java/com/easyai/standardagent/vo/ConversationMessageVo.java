package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 会话消息响应。
 *
 * @param id 消息ID
 * @param role 角色（user / assistant / system）
 * @param content 消息内容
 * @param tokenCount Token 数量
 * @param createTime 创建时间
 */
public record ConversationMessageVo(
    Long id,
    String role,
    String content,
    Integer tokenCount,
    LocalDateTime createTime
) {
}

