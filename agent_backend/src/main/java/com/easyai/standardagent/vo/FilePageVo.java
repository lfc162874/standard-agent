package com.easyai.standardagent.vo;

import java.util.List;

/**
 * 文件分页列表返回模型。
 *
 * @param pageNo 页码
 * @param pageSize 每页数量
 * @param total 总数
 * @param records 列表数据
 */
public record FilePageVo(
    Integer pageNo,
    Integer pageSize,
    Long total,
    List<FileInfoVo> records
) {
}

