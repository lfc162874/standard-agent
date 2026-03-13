package com.easyai.standardagent.modelhook;

import com.easyai.standardagent.memory.MemoryMessage;
import com.easyai.standardagent.memory.MemoryProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 会话长期记忆 Hook。
 * before: 注入历史上下文与提示词
 * after: 保存 user + assistant 消息
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 50)
@RequiredArgsConstructor
public class ConversationMemoryModelHook implements ModelHook {

    private final MemoryProvider memoryProvider;

    @Override
    public ModelHookContext before(ModelHookContext context) {
        if (context == null || context.getConversationId() == null) {
            return context;
        }

        List<MemoryMessage> memoryMessages = memoryProvider.read(context.getConversationId());
        context.setMemoryMessages(memoryMessages);
        // RAG 场景下由 RAG Hook 统一拼装“记忆 + 检索”提示词，避免多处覆盖 prompt。
        if (Boolean.TRUE.equals(context.getRagEnabled())) {
            return context;
        }
        // 预置 prompt 场景下不覆盖业务方拼装结果，仅补充历史记忆前缀。
        if (StringUtils.hasText(context.getPrompt())) {
            context.setPrompt(mergePromptWithMemory(context.getPrompt(), memoryMessages));
            return context;
        }
        context.setPrompt(buildPrompt(context, memoryMessages));
        return context;
    }

    @Override
    public void after(ModelHookContext context) {
        if (context == null || context.getConversationId() == null) {
            return;
        }
        if (!StringUtils.hasText(context.getUserMessage()) || !StringUtils.hasText(context.getAssistantMessage())) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        List<MemoryMessage> messages = List.of(
            new MemoryMessage("user", context.getUserMessage(), estimateTokenCount(context.getUserMessage()), now),
            new MemoryMessage(
                "assistant",
                context.getAssistantMessage(),
                estimateTokenCount(context.getAssistantMessage()),
                now
            )
        );
        memoryProvider.write(context.getConversationId(), messages);
    }

    /**
     * 统一构建模型提示词，避免 Service 层重复拼装上下文。
     */
    private String buildPrompt(ModelHookContext context, List<MemoryMessage> memoryMessages) {
        StringBuilder promptBuilder = new StringBuilder();
        if (StringUtils.hasText(context.getSystemPrompt())) {
            promptBuilder.append(context.getSystemPrompt().trim()).append('\n');
        }
        if (StringUtils.hasText(context.getRolePrompt())) {
            promptBuilder.append(context.getRolePrompt().trim()).append('\n');
        }

        if (!CollectionUtils.isEmpty(memoryMessages)) {
            promptBuilder.append("以下是历史对话（按时间顺序）：\n");
            for (MemoryMessage memoryMessage : memoryMessages) {
                if (memoryMessage == null || !StringUtils.hasText(memoryMessage.getContent())) {
                    continue;
                }
                promptBuilder
                    .append(toRoleLabel(memoryMessage.getRole()))
                    .append("：")
                    .append(memoryMessage.getContent())
                    .append('\n');
            }
        }

        promptBuilder.append("当前用户问题：").append(context.getUserMessage()).append('\n');
        return promptBuilder.toString();
    }

    private String mergePromptWithMemory(String presetPrompt, List<MemoryMessage> memoryMessages) {
        String safePrompt = presetPrompt == null ? "" : presetPrompt.trim();
        if (!StringUtils.hasText(safePrompt)) {
            return safePrompt;
        }
        if (safePrompt.contains("以下是历史对话（按时间顺序）")) {
            return safePrompt;
        }
        if (CollectionUtils.isEmpty(memoryMessages)) {
            return safePrompt;
        }
        StringBuilder historyBuilder = new StringBuilder("以下是历史对话（按时间顺序）：\n");
        for (MemoryMessage memoryMessage : memoryMessages) {
            if (memoryMessage == null || !StringUtils.hasText(memoryMessage.getContent())) {
                continue;
            }
            historyBuilder
                .append(toRoleLabel(memoryMessage.getRole()))
                .append("：")
                .append(memoryMessage.getContent().trim())
                .append('\n');
        }
        String history = historyBuilder.toString().trim();
        if (!StringUtils.hasText(history)) {
            return safePrompt;
        }
        return history + "\n\n" + safePrompt;
    }

    private int estimateTokenCount(String text) {
        if (!StringUtils.hasText(text)) {
            return 1;
        }
        return Math.max(1, text.codePointCount(0, text.length()) / 2);
    }

    private String toRoleLabel(String role) {
        if ("assistant".equalsIgnoreCase(role)) {
            return "助手";
        }
        if ("system".equalsIgnoreCase(role)) {
            return "系统";
        }
        return "用户";
    }
}
