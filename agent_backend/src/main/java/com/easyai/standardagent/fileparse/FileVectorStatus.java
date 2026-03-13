package com.easyai.standardagent.fileparse;

/**
 * 文件向量状态。
 */
public enum FileVectorStatus {
    /**
     * 待构建（尚未触发解析任务）。
     */
    PENDING("PENDING", "待构建"),
    /**
     * 构建中（解析任务执行中）。
     */
    BUILDING("BUILDING", "构建中"),
    /**
     * 构建成功（存在向量分块）。
     */
    READY("READY", "构建成功"),
    /**
     * 已解析但无有效文本分块。
     */
    EMPTY("EMPTY", "无可构建向量"),
    /**
     * 构建失败（解析失败或向量构建失败）。
     */
    FAILED("FAILED", "构建失败");

    private final String code;
    private final String desc;

    FileVectorStatus(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public String code() {
        return code;
    }

    public String desc() {
        return desc;
    }
}
