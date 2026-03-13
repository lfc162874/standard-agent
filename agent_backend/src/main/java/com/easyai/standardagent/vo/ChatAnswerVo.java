package com.easyai.standardagent.vo;

/**
 * 基础问答响应。
 *
 * @param question 用户问题
 * @param answer 模型回答
 */
public record ChatAnswerVo(
    String question,
    String answer
) {
}
