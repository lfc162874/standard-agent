package com.easyai.standardagent.modelhook;

import com.easyai.standardagent.memory.MemoryMessage;
import com.easyai.standardagent.rag.RagReference;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 模型 Hook 上下文。
 * 在 before / model call / after 之间传递统一状态。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ModelHookContext {

    private Long conversationId;

    private String modelName;

    private String systemPrompt;

    private String rolePrompt;

    private String userMessage;

    private String prompt;

    private String assistantMessage;

    private List<MemoryMessage> memoryMessages;

    /**
     * 是否启用 RAG 检索增强（默认 false）。
     */
    private Boolean ragEnabled;

    /**
     * RAG TopK，可按请求覆盖全局配置。
     */
    private Integer ragTopK;

    /**
     * RAG 检索上下文文本。
     */
    private String ragContext;

    /**
     * RAG 引用列表，用于返回可追溯信息。
     */
    private List<RagReference> ragReferences;
}
