package com.easyai.standardagent.service;

import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.ConversationChatRequest;
import com.easyai.standardagent.dto.ConversationCreateRequest;
import com.easyai.standardagent.vo.ConversationChatVo;
import com.easyai.standardagent.vo.ConversationCreateVo;
import com.easyai.standardagent.vo.ConversationDetailVo;
import com.easyai.standardagent.vo.ConversationSummaryVo;

import java.util.List;

/**
 * 会话与长期记忆服务。
 */
public interface ConversationService {

    /**
     * 新建会话。
     */
    ConversationCreateVo create(AuthenticatedUser authenticatedUser, ConversationCreateRequest request);

    /**
     * 查询会话列表。
     */
    List<ConversationSummaryVo> list(AuthenticatedUser authenticatedUser);

    /**
     * 查询会话详情。
     */
    ConversationDetailVo detail(AuthenticatedUser authenticatedUser, Long conversationId);

    /**
     * 发送消息并返回模型回答。
     */
    ConversationChatVo chat(AuthenticatedUser authenticatedUser, Long conversationId, ConversationChatRequest request);
}

