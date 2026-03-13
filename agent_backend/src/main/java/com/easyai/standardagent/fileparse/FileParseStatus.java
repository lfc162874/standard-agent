package com.easyai.standardagent.fileparse;

/**
 * 文件解析状态。
 * 与数据库 parse_status 字段保持一致。
 */
public enum FileParseStatus {
    /**
     * 未解析。
     */
    PENDING(0, "未解析"),
    /**
     * 解析中。
     */
    RUNNING(1, "解析中"),
    /**
     * 解析成功。
     */
    SUCCESS(2, "解析成功"),
    /**
     * 解析失败。
     */
    FAILED(3, "解析失败");

    private final int code;
    private final String desc;

    FileParseStatus(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int code() {
        return code;
    }

    public String desc() {
        return desc;
    }

    /**
     * 根据状态码解析枚举，无法识别时返回 PENDING。
     */
    public static FileParseStatus fromCode(Integer code) {
        if (code != null) {
            for (FileParseStatus value : values()) {
                if (value.code == code) {
                    return value;
                }
            }
        }
        return PENDING;
    }
}
