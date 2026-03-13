package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.Conversation;
import org.apache.ibatis.annotations.Mapper;

/**
 * 会话数据访问接口（MyBatis-Plus Mapper）。
 */
@Mapper
public interface ConversationRepository extends BaseMapper<Conversation> {
}

