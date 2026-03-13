package com.easyai.standardagent.service.impl;

import com.easyai.standardagent.agent.AgentOrchestrator;
import com.easyai.standardagent.dto.StandardDiffRequest;
import com.easyai.standardagent.dto.StandardDraftRequest;
import com.easyai.standardagent.service.StandardService;
import com.easyai.standardagent.vo.StandardDiffVo;
import com.easyai.standardagent.vo.StandardDraftVo;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 标准分析与生成业务实现。
 */
@Service
@RequiredArgsConstructor
public class StandardServiceImpl implements StandardService {

    private final AgentOrchestrator agentOrchestrator;

    /**
     * 调用 Agent 对比两份标准文本差异。
     */
    @Override
    public StandardDiffVo diff(StandardDiffRequest request) {
        String input = "old=" + request.oldStandard() + ", new=" + request.newStandard();
        String result = agentOrchestrator.dispatch("standard_diff", input);
        return new StandardDiffVo("差异分析结果", result);
    }

    /**
     * 调用 Agent 生成标准草案。
     */
    @Override
    public StandardDraftVo draft(StandardDraftRequest request) {
        String input = "topic=" + request.topic() + ", background=" + request.background();
        String result = agentOrchestrator.dispatch("standard_draft", input);
        return new StandardDraftVo(request.topic() + " 标准草案", result);
    }
}
