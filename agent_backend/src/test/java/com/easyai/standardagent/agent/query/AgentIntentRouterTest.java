package com.easyai.standardagent.agent.query;

import com.easyai.standardagent.ai.ModelGateway;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * Agent 意图路由测试。
 */
class AgentIntentRouterTest {

    private final ModelGateway modelGateway = Mockito.mock(ModelGateway.class);
    private final AgentIntentRouter router = new AgentIntentRouter(modelGateway);

    @Test
    void shouldUseRequestModeWhenSpecified() {
        AgentIntentDecision decision = router.resolve("请总结文档", AgentQueryMode.SUMMARY);
        Assertions.assertEquals(AgentIntent.SUMMARY, decision.intent());
        Assertions.assertEquals("REQUEST_MODE", decision.source());
        Mockito.verifyNoInteractions(modelGateway);
    }

    @Test
    void shouldHitRuleBeforeLlm() {
        AgentIntentDecision decision = router.resolve("请对比A和B的差异", AgentQueryMode.AUTO);
        Assertions.assertEquals(AgentIntent.COMPARE, decision.intent());
        Assertions.assertEquals("RULE", decision.source());
        Mockito.verifyNoInteractions(modelGateway);
    }

    @Test
    void shouldFallbackToLlmWhenRuleNotMatched() {
        Mockito.when(modelGateway.generate(Mockito.anyString())).thenReturn("SUMMARY");

        AgentIntentDecision decision = router.resolve("帮我做一个结构化整理", AgentQueryMode.AUTO);

        Assertions.assertEquals(AgentIntent.SUMMARY, decision.intent());
        Assertions.assertEquals("LLM", decision.source());
        Mockito.verify(modelGateway).generate(Mockito.anyString());
    }

    @Test
    void shouldFallbackToQaWhenLlmFails() {
        Mockito.when(modelGateway.generate(Mockito.anyString())).thenThrow(new RuntimeException("mock error"));

        AgentIntentDecision decision = router.resolve("我有一个复杂问题", AgentQueryMode.AUTO);

        Assertions.assertEquals(AgentIntent.QA, decision.intent());
        Assertions.assertEquals("FALLBACK", decision.source());
    }
}
