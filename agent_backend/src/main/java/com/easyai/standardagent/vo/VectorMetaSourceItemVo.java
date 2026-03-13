package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 元数据列表项（用于前端勾选构建）。
 *
 * @param sourceId 来源ID（a001）
 * @param standardNo 标准号（a100）
 * @param standardName 标准名称（a298）
 * @param updateTime 更新时间
 */
public record VectorMetaSourceItemVo(
    String sourceId,
    String standardNo,
    String standardName,
    LocalDateTime updateTime
) {
}
