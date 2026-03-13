package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.Clause;
import org.apache.ibatis.annotations.Mapper;

/**
 * 条款数据访问接口（MyBatis-Plus Mapper）。
 */
@Mapper
public interface ClauseRepository extends BaseMapper<Clause> {
}
