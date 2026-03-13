package com.easyai.standardagent.vo;

import java.util.List;

/**
 * 元数据分页查询结果。
 *
 * @param pageNo 当前页
 * @param pageSize 每页条数
 * @param total 总条数
 * @param records 当前页记录
 */
public record VectorMetaSourcePageVo(
    int pageNo,
    int pageSize,
    long total,
    List<VectorMetaSourceItemVo> records
) {
}
