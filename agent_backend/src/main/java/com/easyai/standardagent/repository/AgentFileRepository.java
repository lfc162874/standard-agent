package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.AgentFile;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文件上传记录访问接口。
 */
@Mapper
public interface AgentFileRepository extends BaseMapper<AgentFile> {
}

