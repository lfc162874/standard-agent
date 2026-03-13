package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.ConversationFileRel;
import org.apache.ibatis.annotations.Mapper;

/**
 * 会话与文件关联数据访问接口。
 */
@Mapper
public interface ConversationFileRelRepository extends BaseMapper<ConversationFileRel> {
}
