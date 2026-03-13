package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 实施建议生成请求。
 *
 * @param draftContent 标准草案内容
 */
public record ImplementationRequest(
    @NotBlank(message = "draftContent 不能为空")
    String draftContent
) {
}
