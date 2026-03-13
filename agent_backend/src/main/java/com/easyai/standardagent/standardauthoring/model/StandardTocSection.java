package com.easyai.standardagent.standardauthoring.model;

/**
 * 标准目录章节结构。
 *
 * @param sectionNo 章节编号
 * @param sectionTitle 章节标题
 * @param sortNo 排序序号
 * @param agentType 负责该章节的 Agent 类型
 */
public record StandardTocSection(
    String sectionNo,
    String sectionTitle,
    Integer sortNo,
    String agentType
) {
}
