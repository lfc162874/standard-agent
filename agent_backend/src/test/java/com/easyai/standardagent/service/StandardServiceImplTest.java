package com.easyai.standardagent.service;

import com.easyai.standardagent.agent.AgentOrchestrator;
import com.easyai.standardagent.dto.StandardDiffRequest;
import com.easyai.standardagent.dto.StandardDraftRequest;
import com.easyai.standardagent.service.impl.StandardServiceImpl;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * 标准服务单元测试。
 */
class StandardServiceImplTest {

    private final AgentOrchestrator agentOrchestrator = Mockito.mock(AgentOrchestrator.class);
    private final StandardServiceImpl standardService = new StandardServiceImpl(agentOrchestrator);

    @Test
    void shouldDiff() {
        Mockito.when(agentOrchestrator.dispatch(Mockito.eq("standard_diff"), Mockito.anyString()))
            .thenReturn("diff-result");

        var result = standardService.diff(new StandardDiffRequest("A", "B"));

        Assertions.assertEquals("差异分析结果", result.summary());
        Assertions.assertEquals("diff-result", result.detail());
    }

    @Test
    void shouldDraft() {
        Mockito.when(agentOrchestrator.dispatch(Mockito.eq("standard_draft"), Mockito.anyString()))
            .thenReturn("draft-result");

        var result = standardService.draft(new StandardDraftRequest("topic", "background"));

        Assertions.assertEquals("topic 标准草案", result.title());
        Assertions.assertEquals("draft-result", result.draftContent());
    }
}
