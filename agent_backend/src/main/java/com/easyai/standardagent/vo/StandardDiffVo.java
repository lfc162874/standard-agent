package com.easyai.standardagent.vo;

/**
 * 标准差异分析响应。
 *
 * @param summary 差异摘要
 * @param detail 差异明细
 */
public record StandardDiffVo(
    String summary,
    String detail
) {
}
