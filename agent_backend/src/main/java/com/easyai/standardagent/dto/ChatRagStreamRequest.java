package com.easyai.standardagent.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * RAG 流式问答请求参数。
 * <p>
 * 设计约束：
 * 1. {@code question} 必须是业务问题文本，不能为空白。
 * 2. {@code topK} 允许前端按请求覆盖检索条数；不传时走后端默认配置。
 * 3. {@code conversationId} 可选，用于启用会话长期记忆（RAG + Memory 同时生效）。
 * 4. 上层 Controller 会触发 Bean Validation，参数不合法直接返回 400。
 * </p>
 *
 * @param question 用户问题文本（最大 4000 字符）
 * @param topK 可选，检索条数（1-20）
 * @param conversationId 可选，会话ID（大于0时生效）
 */
public record ChatRagStreamRequest(
    /**
     * 用户问题文本。
     */
    @NotBlank(message = "question 不能为空")
    @Size(max = 4000, message = "question 长度不能超过 4000")
    String question,
    /**
     * 检索命中条数（TopK）。
     * 不传表示使用 {@code agent.rag.top-k} 默认值。
     */
    @Min(value = 1, message = "topK 最小为 1")
    @Max(value = 20, message = "topK 最大为 20")
    Integer topK,
    /**
     * 会话ID。
     * 传入后将加载对应会话记忆，并在模型返回后写回本轮 user/assistant 消息。
     */
    @Min(value = 1, message = "conversationId 必须大于 0")
    Long conversationId
) {
}
