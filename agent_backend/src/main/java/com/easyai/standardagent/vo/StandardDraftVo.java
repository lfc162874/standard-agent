package com.easyai.standardagent.vo;

/**
 * 标准草案响应。
 *
 * @param title 草案标题
 * @param draftContent 草案正文
 */
public record StandardDraftVo(
    String title,
    String draftContent
) {
}
