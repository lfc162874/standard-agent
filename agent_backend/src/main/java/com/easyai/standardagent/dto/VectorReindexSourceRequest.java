package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 单条源数据重建请求。
 *
 * @param indexType 索引类型：META/CLAUSE
 * @param sourceId 来源ID
 */
public record VectorReindexSourceRequest(
    @NotBlank(message = "indexType 不能为空")
    String indexType,
    @NotBlank(message = "sourceId 不能为空")
    String sourceId
) {
}
