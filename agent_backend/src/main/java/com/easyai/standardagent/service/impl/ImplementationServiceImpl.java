package com.easyai.standardagent.service.impl;

import com.easyai.standardagent.agent.AgentOrchestrator;
import com.easyai.standardagent.dto.ImplementationRequest;
import com.easyai.standardagent.service.ImplementationService;
import com.easyai.standardagent.vo.ImplementationVo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 实施建议业务实现。
 */
@Service
@RequiredArgsConstructor
public class ImplementationServiceImpl implements ImplementationService {

    private final AgentOrchestrator agentOrchestrator;

    /**
     * 调用 Agent 生成实施建议。
     */
    @Override
    public ImplementationVo generate(ImplementationRequest request) {
        String result = agentOrchestrator.dispatch("implementation", request.draftContent());
        return new ImplementationVo(result);
    }
}
