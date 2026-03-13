package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 向量索引别名切换请求。
 *
 * @param indexType 索引类型：META/CLAUSE
 * @param targetIndexName 目标索引名称
 */
public record VectorAliasSwitchRequest(
    @NotBlank(message = "indexType 不能为空")
    String indexType,
    @NotBlank(message = "targetIndexName 不能为空")
    String targetIndexName
) {
}
