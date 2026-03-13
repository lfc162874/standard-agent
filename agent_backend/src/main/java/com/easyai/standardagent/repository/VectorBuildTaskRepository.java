package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.VectorBuildTask;
import org.apache.ibatis.annotations.Mapper;

/**
 * 向量构建任务访问接口。
 */
@Mapper
public interface VectorBuildTaskRepository extends BaseMapper<VectorBuildTask> {
}
