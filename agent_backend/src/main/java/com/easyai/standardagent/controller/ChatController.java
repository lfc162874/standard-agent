package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.ChatAskRequest;
import com.easyai.standardagent.dto.ChatRagStreamRequest;
import com.easyai.standardagent.service.ChatService;
import com.easyai.standardagent.vo.ChatAnswerVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 基础智能问答接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/chat")
public class ChatController {

    private final ChatService chatService;

    /**
     * 基础问答。
     */
    @PostMapping("/ask")
    public ApiResponse<ChatAnswerVo> ask(@Valid @RequestBody ChatAskRequest request) {
        return ApiResponses.success(chatService.ask(request));
    }

    /**
     * 流式问答（SSE）。
     */
    @PostMapping(value = "/ask-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter askStream(@Valid @RequestBody ChatAskRequest request) {
        return chatService.askStream(request);
    }

    /**
     * RAG 流式问答（检索增强）。
     */
    @PostMapping(value = "/rag-ask-stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter ragAskStream(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody ChatRagStreamRequest request
    ) {
        return chatService.ragAskStream(authenticatedUser, request);
    }
}
