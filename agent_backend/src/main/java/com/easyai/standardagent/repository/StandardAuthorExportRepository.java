package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.StandardAuthorExport;
import org.apache.ibatis.annotations.Mapper;

/**
 * 标准编写导出记录数据访问接口。
 */
@Mapper
public interface StandardAuthorExportRepository extends BaseMapper<StandardAuthorExport> {
}
