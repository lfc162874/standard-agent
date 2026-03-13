package com.easyai.standardagent.agent.query;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Agent 多场景 Prompt 组装器。
 */
@Component
public class AgentPromptBuilder {

    /**
     * 按意图生成最终模型 Prompt。
     */
    public String buildPrompt(AgentIntent intent, String question, String evidenceContext, String metadataContext) {
        AgentIntent safeIntent = intent == null ? AgentIntent.QA : intent;
        String safeQuestion = StringUtils.hasText(question) ? question.trim() : "";
        String safeEvidence = StringUtils.hasText(evidenceContext) ? evidenceContext.trim() : "未检索到可用证据。";
        String safeMetadata = StringUtils.hasText(metadataContext) ? metadataContext.trim() : "无";

        return switch (safeIntent) {
            case LOOKUP -> buildLookupPrompt(safeQuestion, safeEvidence, safeMetadata);
            case SUMMARY -> buildSummaryPrompt(safeQuestion, safeEvidence, safeMetadata);
            case COMPARE -> buildComparePrompt(safeQuestion, safeEvidence, safeMetadata);
            case QA -> buildQaPrompt(safeQuestion, safeEvidence, safeMetadata);
        };
    }

    private String buildLookupPrompt(String question, String evidence, String metadata) {
        return """
            你是标准文档定位助手。
            任务目标：帮助用户准确查看指定文件片段，并做简明解释。

            输出要求：
            1. 先给出命中的文件与页码。
            2. 再给出对应原文要点（可适当压缩，不要篡改含义）。
            3. 最后给出一句解释，说明该片段与用户问题的关系。
            4. 若证据不足，直接说明未定位到目标内容，并给出建议（如补充文件ID/页码/关键词）。

            【文件元数据】
            %s

            【证据片段】
            %s

            【用户问题】
            %s
            """.formatted(metadata, evidence, question);
    }

    private String buildQaPrompt(String question, String evidence, String metadata) {
        return """
            你是标准问答助手。
            请严格基于提供的证据回答，不要编造条款或文件内容。

            输出要求：
            1. 先给结论。
            2. 再给关键依据（按点列出，标注文件名与页码）。
            3. 若证据不足，明确说明信息缺口，并给出下一步检索建议。

            【文件元数据】
            %s

            【证据片段】
            %s

            【用户问题】
            %s
            """.formatted(metadata, evidence, question);
    }

    private String buildSummaryPrompt(String question, String evidence, String metadata) {
        return """
            你是标准文档总结助手。
            请按 Map-Reduce 思路先归纳片段，再汇总为结构化结论。

            输出结构：
            一、主题摘要（3-5点）
            二、关键要求与适用范围
            三、实施建议（可执行清单）
            四、风险与注意事项（可选）

            约束：
            1. 仅基于给定证据。
            2. 证据不足时必须提示“总结可能不完整”。

            【文件元数据】
            %s

            【证据片段】
            %s

            【用户问题】
            %s
            """.formatted(metadata, evidence, question);
    }

    private String buildComparePrompt(String question, String evidence, String metadata) {
        return """
            你是标准差异对比助手。
            请基于证据对多文件进行对齐比较，不要输出无依据判断。

            输出结构：
            一、对比维度（术语/范围/要求/指标）
            二、相同点
            三、差异点（逐项说明）
            四、落地建议（如何选型或如何兼容执行）

            约束：
            1. 结论要标明来自哪些文件与页码。
            2. 若某维度证据不足，标记“待补充”。

            【文件元数据】
            %s

            【证据片段】
            %s

            【用户问题】
            %s
            """.formatted(metadata, evidence, question);
    }
}
