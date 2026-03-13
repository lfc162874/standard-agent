package com.easyai.standardagent.vo;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 会话详情响应。
 *
 * @param id 会话ID
 * @param title 会话标题
 * @param modelName 模型名称
 * @param updateTime 更新时间
 * @param messages 消息列表
 * @param files 会话中关联的文件列表
 */
public record ConversationDetailVo(
    Long id,
    String title,
    String modelName,
    LocalDateTime updateTime,
    List<ConversationMessageVo> messages,
    List<ConversationRelatedFileVo> files
) {
}
