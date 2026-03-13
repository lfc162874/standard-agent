package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.AgentFileContent;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文件结构化内容访问接口。
 */
@Mapper
public interface AgentFileContentRepository extends BaseMapper<AgentFileContent> {
}

