package com.easyai.standardagent.vo;

/**
 * 标准编写任务取消响应。
 *
 * @param taskNo 任务号
 * @param canceled 是否已取消
 */
public record StandardAuthorCancelVo(
    String taskNo,
    boolean canceled
) {
}
