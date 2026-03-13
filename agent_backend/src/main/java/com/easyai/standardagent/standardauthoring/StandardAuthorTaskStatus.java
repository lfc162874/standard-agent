package com.easyai.standardagent.standardauthoring;

/**
 * 标准编写任务状态。
 */
public enum StandardAuthorTaskStatus {
    PENDING,
    PLANNING,
    WRITING,
    REVIEWING,
    COMPOSING,
    EXPORTING,
    SUCCESS,
    FAILED,
    CANCELED
}
