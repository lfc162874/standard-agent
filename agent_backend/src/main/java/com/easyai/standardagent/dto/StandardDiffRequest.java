package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 标准差异分析请求。
 *
 * @param oldStandard 旧版标准内容
 * @param newStandard 新版标准内容
 */
public record StandardDiffRequest(
    @NotBlank(message = "oldStandard 不能为空")
    String oldStandard,
    @NotBlank(message = "newStandard 不能为空")
    String newStandard
) {
}
