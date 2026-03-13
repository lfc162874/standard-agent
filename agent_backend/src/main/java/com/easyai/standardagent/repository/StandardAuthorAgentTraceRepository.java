package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.StandardAuthorAgentTrace;
import org.apache.ibatis.annotations.Mapper;

/**
 * 标准编写智能体运行轨迹表 Repository。
 */
@Mapper
public interface StandardAuthorAgentTraceRepository extends BaseMapper<StandardAuthorAgentTrace> {
}

