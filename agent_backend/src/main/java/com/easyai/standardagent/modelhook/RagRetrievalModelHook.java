package com.easyai.standardagent.modelhook;

import com.easyai.standardagent.memory.MemoryMessage;
import com.easyai.standardagent.rag.RagProperties;
import com.easyai.standardagent.rag.RagRetrievalResult;
import com.easyai.standardagent.rag.RagRetrievalService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * RAG 检索增强 Hook。
 * 在模型调用前执行向量检索并将上下文注入 Prompt。
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
@RequiredArgsConstructor
public class RagRetrievalModelHook implements ModelHook {

    private final RagProperties ragProperties;
    private final RagRetrievalService ragRetrievalService;

    @Override
    public ModelHookContext before(ModelHookContext context) {
        if (context == null) {
            return new ModelHookContext();
        }
        if (!Boolean.TRUE.equals(context.getRagEnabled())) {
            return context;
        }
        if (!ragProperties.isEnabled()) {
            log.debug("RAG 功能当前已关闭，跳过检索增强。");
            return context;
        }
        if (!StringUtils.hasText(context.getUserMessage())) {
            return context;
        }

        RagRetrievalResult retrievalResult = ragRetrievalService.retrieve(context.getUserMessage(), context.getRagTopK());
        context.setRagContext(retrievalResult.context());
        // 当前阶段可通过配置关闭引用回传，避免把“检索命中列表”误当成“标准条款引用”展示给用户。
        context.setRagReferences(ragProperties.isReturnReferences() ? retrievalResult.references() : List.of());
        context.setPrompt(buildRagPrompt(context, retrievalResult.context()));
        return context;
    }

    @Override
    public void after(ModelHookContext context) {
        // RAG Hook 在 after 阶段无需额外处理。
    }

    private String buildRagPrompt(ModelHookContext context, String ragContext) {
        String question = context.getUserMessage();
        String contextText = StringUtils.hasText(ragContext) ? ragContext.trim() : "当前未检索到可用标准内容。";
        String memoryText = buildMemoryText(context.getMemoryMessages());
        return """
            你是一个标准行业助手。

            请基于以下标准内容进行归纳分析，并给出用户可执行的建议。
            注意：
            1. 当前阶段无需输出“引用标准/引用条款”编号，不要编造引用来源。
            2. 优先提炼标准核心要求、适用范围、实施要点。
            3. 结合用户问题，输出可落地的行动建议（流程、检查项、风险提示）。
            4. 若上下文不足，请明确说明信息不足，并给出需要补充的数据清单。

            【历史对话记忆】
            %s

            【标准内容】
            %s

            【用户问题】
            %s

            请按以下结构输出：
            一、标准内容摘要（3-5点）
            二、结合问题的分析结论
            三、可执行建议（分点）
            四、风险与注意事项（可选）
            """.formatted(memoryText, contextText, question);
    }

    private String buildMemoryText(List<MemoryMessage> memoryMessages) {
        if (CollectionUtils.isEmpty(memoryMessages)) {
            return "无";
        }
        StringBuilder builder = new StringBuilder();
        for (MemoryMessage memoryMessage : memoryMessages) {
            if (memoryMessage == null || !StringUtils.hasText(memoryMessage.getContent())) {
                continue;
            }
            String role = "user".equalsIgnoreCase(memoryMessage.getRole()) ? "用户" : "助手";
            builder.append(role).append("：").append(memoryMessage.getContent().trim()).append('\n');
        }
        String text = builder.toString().trim();
        return StringUtils.hasText(text) ? text : "无";
    }
}
