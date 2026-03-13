package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 标准草案生成请求。
 *
 * @param topic 草案主题
 * @param background 背景说明
 */
public record StandardDraftRequest(
    @NotBlank(message = "topic 不能为空")
    String topic,
    @NotBlank(message = "background 不能为空")
    String background
) {
}
