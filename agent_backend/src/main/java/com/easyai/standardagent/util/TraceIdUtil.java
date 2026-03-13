package com.easyai.standardagent.util;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.slf4j.MDC;

/**
 * TraceId 工具类。
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TraceIdUtil {

    private static final String TRACE_ID = "traceId";

    /**
     * 获取当前线程上下文中的 traceId。
     */
    public static String getTraceId() {
        return MDC.get(TRACE_ID);
    }
}
