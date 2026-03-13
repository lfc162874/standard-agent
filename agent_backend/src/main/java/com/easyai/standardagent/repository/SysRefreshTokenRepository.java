package com.easyai.standardagent.repository;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.easyai.standardagent.domain.SysRefreshToken;
import org.apache.ibatis.annotations.Mapper;

/**
 * 刷新令牌数据访问接口（MyBatis-Plus Mapper）。
 */
@Mapper
public interface SysRefreshTokenRepository extends BaseMapper<SysRefreshToken> {
}
