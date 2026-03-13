package com.easyai.standardagent.standardauthoring;

/**
 * 标准编写任务消息。
 *
 * @param taskId 任务ID
 * @param taskNo 任务号
 * @param messageType 消息类型：FULL/EXPORT_ONLY
 */
public record StandardAuthorTaskMessage(
    Long taskId,
    String taskNo,
    String messageType
) {

    public static final String TYPE_FULL = "FULL";
    public static final String TYPE_EXPORT_ONLY = "EXPORT_ONLY";
}
