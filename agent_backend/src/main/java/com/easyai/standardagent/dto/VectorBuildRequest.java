package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 向量构建任务请求。
 *
 * @param indexType 索引类型：META/CLAUSE
 * @param buildMode 构建模式：FULL/INCREMENTAL
 * @param autoSwitchAlias 是否自动切换别名
 */
public record VectorBuildRequest(
    @NotBlank(message = "indexType 不能为空")
    String indexType,
    @NotBlank(message = "buildMode 不能为空")
    String buildMode,
    Boolean autoSwitchAlias
) {
}
