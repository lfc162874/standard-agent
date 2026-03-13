package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.StandardAuthorSection;
import org.apache.ibatis.annotations.Mapper;

/**
 * 标准编写章节数据访问接口。
 */
@Mapper
public interface StandardAuthorSectionRepository extends BaseMapper<StandardAuthorSection> {
}
