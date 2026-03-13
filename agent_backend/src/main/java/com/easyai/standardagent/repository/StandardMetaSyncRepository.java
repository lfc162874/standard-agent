package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.StandardMetaSync;
import org.apache.ibatis.annotations.Mapper;

/**
 * 标准元数据同步表访问接口。
 */
@Mapper
public interface StandardMetaSyncRepository extends BaseMapper<StandardMetaSync> {
}
