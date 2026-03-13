package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 基础问答请求。
 *
 * @param question 用户输入的问题
 */
public record ChatAskRequest(
    @NotBlank(message = "question 不能为空")
    @Size(max = 4000, message = "question 长度不能超过 4000")
    String question
) {
}
