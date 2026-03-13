package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.ConversationMessage;
import org.apache.ibatis.annotations.Mapper;

/**
 * 会话消息数据访问接口（MyBatis-Plus Mapper）。
 */
@Mapper
public interface ConversationMessageRepository extends BaseMapper<ConversationMessage> {
}

