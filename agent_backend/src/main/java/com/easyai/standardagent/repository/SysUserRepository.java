package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.SysUser;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户数据访问接口（MyBatis-Plus Mapper）。
 */
@Mapper
public interface SysUserRepository extends BaseMapper<SysUser> {
}
