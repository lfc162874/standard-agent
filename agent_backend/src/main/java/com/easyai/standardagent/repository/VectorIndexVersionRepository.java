package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.VectorIndexVersion;
import org.apache.ibatis.annotations.Mapper;

/**
 * 向量索引版本访问接口。
 */
@Mapper
public interface VectorIndexVersionRepository extends BaseMapper<VectorIndexVersion> {
}
