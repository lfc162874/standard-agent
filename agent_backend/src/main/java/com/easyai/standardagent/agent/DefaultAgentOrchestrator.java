package com.easyai.standardagent.agent;

import com.easyai.standardagent.ai.ModelGateway;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 默认 Agent 调度实现。
 * 当前以 taskType + input 拼装提示词，便于后续替换为真实多工具编排逻辑。
 */
@Component
@RequiredArgsConstructor
public class DefaultAgentOrchestrator implements AgentOrchestrator {

    private final ModelGateway modelGateway;

    /**
     * 根据任务类型分发请求到模型网关。
     */
    @Override
    public String dispatch(String taskType, String input) {
        String prompt = "taskType=" + taskType + ", input=" + input;
        return modelGateway.generate(prompt);
    }
}
