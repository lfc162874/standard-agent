package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 标准编写章节列表项。
 *
 * @param sectionNo 章节编号
 * @param sectionTitle 章节标题
 * @param status 章节状态
 * @param wordCount 字数
 * @param updatedAt 更新时间
 */
public record StandardAuthorSectionItemVo(
    String sectionNo,
    String sectionTitle,
    String status,
    Integer wordCount,
    LocalDateTime updatedAt
) {
}
