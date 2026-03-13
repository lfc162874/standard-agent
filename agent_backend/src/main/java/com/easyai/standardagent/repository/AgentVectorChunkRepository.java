package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.AgentVectorChunk;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文件向量分块访问接口。
 */
@Mapper
public interface AgentVectorChunkRepository extends BaseMapper<AgentVectorChunk> {
}

