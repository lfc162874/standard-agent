package com.easyai.standardagent.ai;

import com.alibaba.dashscope.aigc.multimodalconversation.MultiModalConversation;
import com.alibaba.dashscope.aigc.multimodalconversation.MultiModalConversationParam;
import com.alibaba.dashscope.aigc.multimodalconversation.MultiModalConversationResult;
import com.alibaba.dashscope.common.MultiModalMessage;
import com.alibaba.dashscope.common.Role;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * 基于 DashScope Java SDK 的多模态模型网关实现。
 * 按你的要求直接使用 MultiModalConversation.call()，避免模型与端点不匹配。
 * 当 agent.model.provider=dashscope 时启用。
 */
@Component
@ConditionalOnProperty(prefix = "agent.model", name = "provider", havingValue = "dashscope")
public class DashScopeModelGateway implements ModelGateway {

    private static final Logger log = LoggerFactory.getLogger(DashScopeModelGateway.class);

    private static final String CONTENT_KEY_TEXT = "text";

    /**
     * DashScope API Key，按要求从配置文件读取。
     */
    @Value("${spring.ai.dashscope.api-key:}")
    private String apiKey;

    /**
     * 模型名称，默认使用多模态模型，避免误走文本端点。
     */
    @Value("${spring.ai.dashscope.chat.options.model:qwen3-vl-plus}")
    private String model;

    /**
     * 采样温度参数，控制回答随机性。
     */
    @Value("${spring.ai.dashscope.chat.options.temperature:0.7}")
    private Float temperature;

    /**
     * 调用 Qwen 模型完成问答生成。
     */
    @Override
    public String generate(String prompt) {
        checkApiKey();
        MultiModalConversationParam param = buildParam(prompt, false);

        try {
            MultiModalConversation conversation = new MultiModalConversation();
            MultiModalConversationResult result = conversation.call(param);
            String answer = extractText(result);
            if (!StringUtils.hasText(answer)) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模型未返回有效内容");
            }
            return answer.trim();
        } catch (Exception ex) {
            log.error("DashScope 多模态调用失败，model={}", model, ex);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模型调用失败：" + ex.getMessage());
        }
    }

    /**
     * 流式调用 Qwen 模型完成问答生成。
     * 使用 streamCall + incrementalOutput，实现增量输出。
     */
    @Override
    public void generateStream(String prompt, Consumer<String> chunkConsumer) {
        checkApiKey();
        if (chunkConsumer == null) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "流式回调不能为空");
        }
        MultiModalConversationParam param = buildParam(prompt, true);

        try {
            MultiModalConversation conversation = new MultiModalConversation();
            conversation.streamCall(param).blockingForEach(result -> {
                String chunk = extractText(result);
                if (StringUtils.hasLength(chunk)) {
                    chunkConsumer.accept(chunk);
                }
            });
        } catch (Exception ex) {
            log.error("DashScope 多模态流式调用失败，model={}", model, ex);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模型流式调用失败：" + ex.getMessage());
        }
    }

    /**
     * 构建多模态请求参数。当前问答场景仅使用 text 内容，但走多模态端点。
     */
    private MultiModalConversationParam buildParam(String prompt, boolean incrementalOutput) {
        MultiModalMessage systemMessage = MultiModalMessage.builder()
            .role(Role.SYSTEM.getValue())
            .content(List.of(Collections.singletonMap(CONTENT_KEY_TEXT,
                    """
                            你是 Easy 标准智能体系统中的专业问答助手。
                            
                            行为规范：
                            
                            1. 严格遵循当前对话设定的角色。
                            2. 不解释角色来源。
                            3. 不说明记忆机制。
                            4. 不提及“根据上下文”“根据之前对话”等表达。
                            5. 当用户询问当前角色时，仅回答角色名称本身。
                            
                            保持专业、自然、直接的表达风格。""")))
            .build();

        MultiModalMessage userMessage = MultiModalMessage.builder()
            .role(Role.USER.getValue())
            .content(List.of(Collections.singletonMap(CONTENT_KEY_TEXT, prompt)))
            .build();

        return MultiModalConversationParam.builder()
            .apiKey(apiKey.trim())
            .model(model)
            .temperature(temperature)
            .incrementalOutput(incrementalOutput)
            .message(systemMessage)
            .message(userMessage)
            .build();
    }

    /**
     * 启动时可改配置，运行时每次调用也做校验，避免空 Key 触发难排查异常。
     */
    private void checkApiKey() {
        if (!StringUtils.hasText(apiKey)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "DashScope API Key 未配置");
        }
    }

    /**
     * 从多模态返回结构中提取文本。
     */
    private String extractText(MultiModalConversationResult result) {
        if (result == null || result.getOutput() == null || result.getOutput().getChoices() == null) {
            return null;
        }

        for (var choice : result.getOutput().getChoices()) {
            if (choice == null || choice.getMessage() == null || choice.getMessage().getContent() == null) {
                continue;
            }

            String text = extractTextFromContent(choice.getMessage().getContent());
            if (StringUtils.hasText(text)) {
                return text;
            }
        }

        return null;
    }

    /**
     * 内容列表中每个元素为 Map 结构，例如 {"text":"..."}。
     */
    private String extractTextFromContent(List<Map<String, Object>> contentList) {
        StringBuilder answerBuilder = new StringBuilder();
        for (Map<String, Object> contentItem : contentList) {
            if (contentItem == null) {
                continue;
            }
            Object value = contentItem.get(CONTENT_KEY_TEXT);
            if (value instanceof String text && StringUtils.hasLength(text)) {
                if (answerBuilder.length() > 0) {
                    answerBuilder.append('\n');
                }
                answerBuilder.append(text);
            }
        }
        return answerBuilder.length() == 0 ? null : answerBuilder.toString();
    }
}
