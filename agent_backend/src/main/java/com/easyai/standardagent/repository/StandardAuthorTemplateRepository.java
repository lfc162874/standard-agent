package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.StandardAuthorTemplate;
import org.apache.ibatis.annotations.Mapper;

/**
 * 标准编写模板库数据访问接口。
 */
@Mapper
public interface StandardAuthorTemplateRepository extends BaseMapper<StandardAuthorTemplate> {
}
