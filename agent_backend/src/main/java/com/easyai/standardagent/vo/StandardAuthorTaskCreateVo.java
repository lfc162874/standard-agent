package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * 标准编写任务创建响应。
 *
 * @param taskNo 任务号
 * @param status 任务状态
 * @param progressPercent 进度百分比
 * @param createdAt 创建时间
 */
public record StandardAuthorTaskCreateVo(
    String taskNo,
    String status,
    Integer progressPercent,
    LocalDateTime createdAt
) {
}
