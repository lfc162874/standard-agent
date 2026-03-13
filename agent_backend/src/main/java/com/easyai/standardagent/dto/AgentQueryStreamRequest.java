package com.easyai.standardagent.dto;

import com.easyai.standardagent.agent.query.AgentQueryMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Agent 多PDF流式问答请求。
 *
 * @param question 用户问题
 * @param mode 查询模式（AUTO/LOOKUP/QA/SUMMARY/COMPARE）
 * @param fileIds 可选，限定检索文件范围
 * @param conversationId 可选，会话ID
 * @param topK 可选，检索条数
 */
public record AgentQueryStreamRequest(
    @NotBlank(message = "question 不能为空")
    @Size(max = 4000, message = "question 长度不能超过 4000")
    String question,

    AgentQueryMode mode,

    @Size(max = 200, message = "fileIds 数量不能超过 200")
    List<@Min(value = 1, message = "fileId 必须大于 0") Long> fileIds,

    @Min(value = 1, message = "conversationId 必须大于 0")
    Long conversationId,

    @Min(value = 1, message = "topK 最小为 1")
    @Max(value = 50, message = "topK 最大为 50")
    Integer topK
) {
}
