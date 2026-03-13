package com.easyai.standardagent.service;

import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.AgentQueryStreamRequest;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Agent 多PDF流式问答服务。
 */
public interface AgentQueryService {

    /**
     * Agent 流式问答（SSE）。
     */
    SseEmitter queryStream(AuthenticatedUser authenticatedUser, AgentQueryStreamRequest request);
}
