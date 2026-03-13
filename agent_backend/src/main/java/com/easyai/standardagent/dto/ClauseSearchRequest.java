package com.easyai.standardagent.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * 条款搜索请求。
 *
 * @param question 用户问题/关键词
 */
public record ClauseSearchRequest(
    @NotBlank(message = "question 不能为空")
    String question
) {
}
