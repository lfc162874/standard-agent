package com.easyai.standardagent.agent.query;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/**
 * Agent Prompt 构建测试。
 */
class AgentPromptBuilderTest {

    private final AgentPromptBuilder promptBuilder = new AgentPromptBuilder();

    @Test
    void shouldBuildLookupPrompt() {
        String prompt = promptBuilder.buildPrompt(
            AgentIntent.LOOKUP,
            "请看第3页",
            "【证据1】...",
            "- 文件ID=1"
        );

        Assertions.assertTrue(prompt.contains("标准文档定位助手"));
        Assertions.assertTrue(prompt.contains("【用户问题】"));
        Assertions.assertTrue(prompt.contains("请看第3页"));
    }

    @Test
    void shouldBuildQaPromptWhenIntentMissing() {
        String prompt = promptBuilder.buildPrompt(null, "这个标准要求是什么", "", "");
        Assertions.assertTrue(prompt.contains("标准问答助手"));
        Assertions.assertTrue(prompt.contains("未检索到可用证据"));
    }

    @Test
    void shouldBuildComparePrompt() {
        String prompt = promptBuilder.buildPrompt(
            AgentIntent.COMPARE,
            "比较A和B",
            "【证据1】...",
            "- 文件ID=1"
        );
        Assertions.assertTrue(prompt.contains("标准差异对比助手"));
        Assertions.assertTrue(prompt.contains("相同点"));
        Assertions.assertTrue(prompt.contains("差异点"));
    }
}
