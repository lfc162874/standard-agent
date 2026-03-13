package com.easyai.standardagent.vo;

/**
 * 条款响应对象。
 *
 * @param id 条款 ID
 * @param title 条款标题
 * @param content 条款内容
 */
public record ClauseVo(
    Long id,
    String title,
    String content
) {
}
