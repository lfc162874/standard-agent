package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.StandardDocument;
import org.apache.ibatis.annotations.Mapper;

/**
 * 标准文档数据访问接口（MyBatis-Plus Mapper）。
 */
@Mapper
public interface StandardDocumentRepository extends BaseMapper<StandardDocument> {
}
