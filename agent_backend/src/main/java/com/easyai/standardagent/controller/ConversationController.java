package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.ConversationChatRequest;
import com.easyai.standardagent.dto.ConversationCreateRequest;
import com.easyai.standardagent.service.ConversationService;
import com.easyai.standardagent.vo.ConversationChatVo;
import com.easyai.standardagent.vo.ConversationCreateVo;
import com.easyai.standardagent.vo.ConversationDetailVo;
import com.easyai.standardagent.vo.ConversationSummaryVo;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 会话与长期记忆接口。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/conversations")
public class ConversationController {

    private final ConversationService conversationService;

    /**
     * 新建会话。
     */
    @PostMapping
    public ApiResponse<ConversationCreateVo> create(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @Valid @RequestBody(required = false) ConversationCreateRequest request
    ) {
        ConversationCreateRequest safeRequest = request == null ? new ConversationCreateRequest(null, null) : request;
        return ApiResponses.success(conversationService.create(authenticatedUser, safeRequest));
    }

    /**
     * 获取会话列表。
     */
    @GetMapping
    public ApiResponse<List<ConversationSummaryVo>> list(@AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ApiResponses.success(conversationService.list(authenticatedUser));
    }

    /**
     * 获取会话详情。
     */
    @GetMapping("/{id}")
    public ApiResponse<ConversationDetailVo> detail(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("id") Long conversationId
    ) {
        return ApiResponses.success(conversationService.detail(authenticatedUser, conversationId));
    }

    /**
     * 在会话中发送消息。
     */
    @PostMapping("/{id}/chat")
    public ApiResponse<ConversationChatVo> chat(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("id") Long conversationId,
        @Valid @RequestBody ConversationChatRequest request
    ) {
        return ApiResponses.success(conversationService.chat(authenticatedUser, conversationId, request));
    }
}

