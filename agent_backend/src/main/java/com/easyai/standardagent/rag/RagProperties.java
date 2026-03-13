package com.easyai.standardagent.rag;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RAG 检索增强配置（绑定 {@code agent.rag.*}）。
 * <p>
 * 规范说明：
 * 1. 仅负责配置承载，不做业务逻辑判断。
 * 2. 默认值以“可直接本地运行”为原则，生产环境可按实际成本与效果调优。
 * 3. 所有字段均支持在配置中心或环境变量覆盖。
 * </p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.rag")
public class RagProperties {

    /**
     * 是否启用 RAG 检索增强总开关。
     * true：执行检索增强；false：跳过检索，仅走普通生成。
     */
    private boolean enabled = true;

    /**
     * 默认检索条数（TopK）。
     * 当请求未传 topK 或传入值非法时使用该值。
     */
    private int topK = 5;

    /**
     * 最大上下文字符数，用于限制注入 Prompt 的检索内容长度。
     * 该值过大可能增加模型时延与费用，过小可能影响回答准确率。
     */
    private int maxContextChars = 6000;

    /**
     * 单条引用文本最大长度。
     * 超过后会截断并补 "..."，避免前端展示过长片段。
     */
    private int referenceTextMaxChars = 300;

    /**
     * 最低相似度阈值。
     * null 表示不启用阈值过滤；有值时会过滤低于阈值的命中项。
     */
    private Double minScore = null;

    /**
     * 是否向前端返回引用列表。
     * 当前阶段若仅有检索命中而无“可验证条款引用”，建议设为 false。
     */
    private boolean returnReferences = false;
}
