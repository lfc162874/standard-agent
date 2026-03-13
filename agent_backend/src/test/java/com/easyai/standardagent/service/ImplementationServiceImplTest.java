package com.easyai.standardagent.service;

import com.easyai.standardagent.agent.AgentOrchestrator;
import com.easyai.standardagent.dto.ImplementationRequest;
import com.easyai.standardagent.service.impl.ImplementationServiceImpl;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * 实施建议服务单元测试。
 */
class ImplementationServiceImplTest {

    private final AgentOrchestrator agentOrchestrator = Mockito.mock(AgentOrchestrator.class);
    private final ImplementationServiceImpl implementationService = new ImplementationServiceImpl(agentOrchestrator);

    @Test
    void shouldGenerateSuggestion() {
        Mockito.when(agentOrchestrator.dispatch("implementation", "draft"))
            .thenReturn("建议A");

        var result = implementationService.generate(new ImplementationRequest("draft"));

        Assertions.assertEquals("建议A", result.suggestion());
    }
}
