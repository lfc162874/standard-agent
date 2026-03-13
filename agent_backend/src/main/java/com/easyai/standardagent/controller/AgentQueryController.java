package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.AgentQueryStreamRequest;
import com.easyai.standardagent.service.AgentQueryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Agent 多PDF流式问答接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/agent")
public class AgentQueryController {

    private final AgentQueryService agentQueryService;

    /**
     * Agent 流式问答（SSE）。
     */
    @PostMapping(value = "/query-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter queryStream(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody AgentQueryStreamRequest request
    ) {
        // 控制层只做“参数接收 + 鉴权用户透传”，业务编排统一下沉到 Service。
        // 这样 Controller 保持薄层，后续扩展同步接口或多端协议时更容易复用核心逻辑。
        return agentQueryService.queryStream(authenticatedUser, request);
    }
}
