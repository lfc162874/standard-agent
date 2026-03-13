package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.AgentFileParseResult;
import org.apache.ibatis.annotations.Mapper;

/**
 * 文件 OCR 解析结果访问接口。
 */
@Mapper
public interface AgentFileParseResultRepository extends BaseMapper<AgentFileParseResult> {
}

