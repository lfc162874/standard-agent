package com.easyai.standardagent.vo;

/**
 * 文件结构化内容条目。
 *
 * @param id 内容ID
 * @param pageNo 页码
 * @param contentType 内容类型
 * @param contentTextPreview 文本预览
 * @param contentJsonPreview 结构化JSON预览
 * @param sortNo 排序号
 */
public record FileContentItemVo(
    Long id,
    Integer pageNo,
    String contentType,
    String contentTextPreview,
    String contentJsonPreview,
    Integer sortNo
) {
}
