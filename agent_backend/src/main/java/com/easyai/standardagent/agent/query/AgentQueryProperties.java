package com.easyai.standardagent.agent.query;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Agent 多PDF问答配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.query")
public class AgentQueryProperties {

    /**
     * 自动筛选候选文件上限。
     */
    private int maxAutoFiles = 20;

    /**
     * 默认检索条数（topK）。
     */
    private int defaultTopK = 8;

    /**
     * 请求允许的最大 topK。
     */
    private int maxTopK = 20;

    /**
     * 证据上下文最大字符数。
     */
    private int maxContextChars = 10000;

    /**
     * 单条证据最大字符数。
     */
    private int maxEvidenceContentChars = 1000;

    /**
     * 单 Tool 执行超时时间（毫秒）。
     */
    private int toolTimeoutMs = 2500;

    /**
     * 关键词回退检索最大命中条数。
     */
    private int maxKeywordFallbackHits = 8;
}
