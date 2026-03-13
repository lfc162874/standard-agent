package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.StandardAuthorReference;
import org.apache.ibatis.annotations.Mapper;

/**
 * 标准编写证据引用数据访问接口。
 */
@Mapper
public interface StandardAuthorReferenceRepository extends BaseMapper<StandardAuthorReference> {
}
