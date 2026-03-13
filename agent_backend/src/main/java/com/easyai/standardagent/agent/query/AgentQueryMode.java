package com.easyai.standardagent.agent.query;

import com.fasterxml.jackson.annotation.JsonCreator;

import java.util.Locale;

/**
 * Agent 查询模式。
 */
public enum AgentQueryMode {
    AUTO,
    LOOKUP,
    QA,
    SUMMARY,
    COMPARE;

    /**
     * 兼容大小写输入，非法值交由上层兜底为 AUTO。
     */
    @JsonCreator
    public static AgentQueryMode fromValue(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return AgentQueryMode.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
