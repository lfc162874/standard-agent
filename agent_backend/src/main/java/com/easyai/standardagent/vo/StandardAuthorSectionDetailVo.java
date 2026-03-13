package com.easyai.standardagent.vo;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 标准编写章节详情。
 *
 * @param taskNo 任务号
 * @param sectionNo 章节编号
 * @param sectionTitle 章节标题
 * @param status 章节状态
 * @param contentMd 章节正文
 * @param references 章节引用证据
 * @param updatedAt 更新时间
 */
public record StandardAuthorSectionDetailVo(
    String taskNo,
    String sectionNo,
    String sectionTitle,
    String status,
    String contentMd,
    List<StandardAuthorReferenceItemVo> references,
    LocalDateTime updatedAt
) {
}
