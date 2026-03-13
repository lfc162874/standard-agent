package com.easyai.standardagent.vo;

import java.util.List;

/**
 * 文件结构化内容分页结果。
 *
 * @param fileId 文件ID
 * @param pageNo 页码
 * @param pageSize 每页数量
 * @param total 总数
 * @param records 内容记录
 */
public record FileContentPageVo(
    Long fileId,
    Integer pageNo,
    Integer pageSize,
    Long total,
    List<FileContentItemVo> records
) {
}
