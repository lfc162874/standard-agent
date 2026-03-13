package com.easyai.standardagent.ai;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.function.Consumer;

/**
 * 模型网关 Mock 实现。
 * 作为脚手架默认实现，确保在未接入真实模型时服务可运行。
 */
@Component
@ConditionalOnProperty(prefix = "agent.model", name = "provider", havingValue = "mock", matchIfMissing = true)
public class MockModelGateway implements ModelGateway {

    @Override
    public String generate(String prompt) {
        return "[mock-model-response] " + prompt;
    }

    /**
     * Mock 流式输出：一次性返回完整内容，便于前端联调 SSE 流程。
     */
    @Override
    public void generateStream(String prompt, Consumer<String> chunkConsumer) {
        chunkConsumer.accept(generate(prompt));
    }
}
