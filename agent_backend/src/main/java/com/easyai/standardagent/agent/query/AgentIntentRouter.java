package com.easyai.standardagent.agent.query;

import com.easyai.standardagent.ai.ModelGateway;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Agent 意图路由器。
 * 规则优先，规则未命中时回退 LLM 分类。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AgentIntentRouter {

    private static final Map<AgentIntent, String[]> RULE_KEYWORDS = new LinkedHashMap<>();

    static {
        RULE_KEYWORDS.put(AgentIntent.COMPARE, new String[]{"对比", "比较", "区别", "差异", "不同", "哪份", "哪个更"});
        RULE_KEYWORDS.put(AgentIntent.SUMMARY, new String[]{"总结", "概括", "摘要", "提炼", "综述", "梳理", "要点"});
        RULE_KEYWORDS.put(AgentIntent.LOOKUP, new String[]{"第", "页", "章节", "条款", "原文", "定位", "查看", "帮我看"});
    }

    private final ModelGateway modelGateway;

    /**
     * 解析意图。
     */
    public AgentIntentDecision resolve(String question, AgentQueryMode mode) {
        AgentQueryMode safeMode = mode == null ? AgentQueryMode.AUTO : mode;
        if (safeMode != AgentQueryMode.AUTO) {
            return new AgentIntentDecision(toIntent(safeMode), "REQUEST_MODE", "前端显式指定模式");
        }

        AgentIntent byRule = resolveByRule(question);
        if (byRule != null) {
            return new AgentIntentDecision(byRule, "RULE", "命中规则关键词");
        }

        AgentIntent byLlm = resolveByLlm(question);
        if (byLlm != null) {
            return new AgentIntentDecision(byLlm, "LLM", "规则未命中，采用模型分类");
        }

        return new AgentIntentDecision(AgentIntent.QA, "FALLBACK", "分类失败，回退默认 QA");
    }

    private AgentIntent resolveByRule(String question) {
        if (!StringUtils.hasText(question)) {
            return null;
        }
        String normalized = question.trim();
        for (Map.Entry<AgentIntent, String[]> entry : RULE_KEYWORDS.entrySet()) {
            for (String keyword : entry.getValue()) {
                if (normalized.contains(keyword)) {
                    return entry.getKey();
                }
            }
        }
        return null;
    }

    private AgentIntent resolveByLlm(String question) {
        if (!StringUtils.hasText(question)) {
            return null;
        }
        String prompt = """
            你是意图分类器。
            请将用户问题分类为以下四类之一：LOOKUP、QA、SUMMARY、COMPARE。
            规则：
            1. LOOKUP：查看某页/某章/某段原文。
            2. QA：基于文档进行一般问答。
            3. SUMMARY：让你总结文档或提炼要点。
            4. COMPARE：让你比较多份文档差异。

            用户问题：%s

            仅返回一个标签（LOOKUP/QA/SUMMARY/COMPARE），不要返回其他内容。
            """.formatted(question.trim());

        try {
            String answer = modelGateway.generate(prompt);
            if (!StringUtils.hasText(answer)) {
                return null;
            }
            String upper = answer.trim().toUpperCase(Locale.ROOT);
            if (upper.contains("LOOKUP")) {
                return AgentIntent.LOOKUP;
            }
            if (upper.contains("SUMMARY")) {
                return AgentIntent.SUMMARY;
            }
            if (upper.contains("COMPARE")) {
                return AgentIntent.COMPARE;
            }
            if (upper.contains("QA")) {
                return AgentIntent.QA;
            }
        } catch (Exception ex) {
            log.warn("意图分类模型调用失败，回退默认 QA。reason={}", ex.getMessage());
        }
        return null;
    }

    private AgentIntent toIntent(AgentQueryMode mode) {
        return switch (mode) {
            case LOOKUP -> AgentIntent.LOOKUP;
            case QA -> AgentIntent.QA;
            case SUMMARY -> AgentIntent.SUMMARY;
            case COMPARE -> AgentIntent.COMPARE;
            case AUTO -> AgentIntent.QA;
        };
    }
}
