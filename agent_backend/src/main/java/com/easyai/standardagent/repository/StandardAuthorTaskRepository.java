package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.StandardAuthorTask;
import org.apache.ibatis.annotations.Mapper;

/**
 * 标准编写任务数据访问接口。
 */
@Mapper
public interface StandardAuthorTaskRepository extends BaseMapper<StandardAuthorTask> {
}
