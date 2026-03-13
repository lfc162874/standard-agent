package com.easyai.standardagent.vector;

import com.easyai.standardagent.domain.Clause;
import com.easyai.standardagent.domain.StandardMetaSync;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 语义拼装器。
 * 按文档规范将结构化字段拼装为可向量化文本。
 */
@Component
public class VectorSemanticAssembler {

    /**
     * 按第十五章模板拼装标准元数据语义文本。
     */
    public String assembleMeta(StandardMetaSync meta) {
        StringBuilder builder = new StringBuilder();
        appendLabeledLine(builder, "标准编号", meta.getA100());
        appendLabeledLine(builder, "标准简写", meta.getA100sim());

        appendBlankLine(builder);
        appendLabeledLine(builder, "标准名称", meta.getA298());
        appendLabeledLine(builder, "原文题名", meta.getA301());
        appendLabeledLine(builder, "英文题名", meta.getA302());

        appendBlankLine(builder);
        appendLabeledLine(builder, "发布单位", meta.getA104cn());
        appendLabeledLine(builder, "发布日期", meta.getA101());
        appendLabeledLine(builder, "实施日期", meta.getA205());
        appendLabeledLine(builder, "标准状态", meta.getA200());
        appendLabeledLine(builder, "有效区域", meta.getA203());

        appendBlankLine(builder);
        appendLabeledLine(builder, "适用范围与摘要", meta.getA330());

        appendBlankLine(builder);
        appendLabeledLine(builder, "引用标准", meta.getA502());
        appendBlankLine(builder);
        appendLabeledLine(builder, "代替标准", meta.getA461());
        appendBlankLine(builder);
        appendLabeledLine(builder, "被代替标准", meta.getA462());
        appendBlankLine(builder);
        appendLabeledLine(builder, "采标情况", meta.getA800());
        appendBlankLine(builder);
        appendLabeledLine(builder, "中国标准分类", meta.getA825cn());
        appendBlankLine(builder);
        appendLabeledLine(builder, "国际标准分类", meta.getA826cn());

        String enhancement = buildMetaEnhancement(meta);
        if (StringUtils.hasText(enhancement)) {
            appendBlankLine(builder);
            builder.append(enhancement);
        }
        return builder.toString().trim();
    }

    /**
     * 拼装标准条款语义文本。
     */
    public String assembleClause(Clause clause) {
        StringBuilder builder = new StringBuilder();
        appendLabeledLine(builder, "标准编号", clause.getStandardId());
        appendLabeledLine(builder, "条款编号", clause.getClauseNo());
        appendLabeledLine(builder, "条款标题", clause.getTitle());
        appendLabeledLine(builder, "条款内容", clause.getContent());
        return builder.toString().trim();
    }

    private String buildMetaEnhancement(StandardMetaSync meta) {
        if (!StringUtils.hasText(meta.getA104cn()) && !StringUtils.hasText(meta.getA203()) && !StringUtils.hasText(meta.getA298())) {
            return null;
        }
        return "本标准由 %s 发布，适用于 %s 范围，主要规范 %s 相关技术要求。".formatted(
            safeText(meta.getA104cn(), "相关机构"),
            safeText(meta.getA203(), "相关区域"),
            safeText(meta.getA298(), "标准主题")
        );
    }

    private void appendLabeledLine(StringBuilder builder, String label, String value) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        if (builder.length() > 0 && builder.charAt(builder.length() - 1) != '\n') {
            builder.append('\n');
        }
        builder.append(label).append('：').append(value.trim()).append('\n');
    }

    private void appendBlankLine(StringBuilder builder) {
        if (builder.length() > 0 && builder.charAt(builder.length() - 1) != '\n') {
            builder.append('\n');
        }
        if (builder.length() > 0) {
            builder.append('\n');
        }
    }

    private String safeText(String text, String defaultText) {
        return StringUtils.hasText(text) ? text.trim() : defaultText;
    }
}
