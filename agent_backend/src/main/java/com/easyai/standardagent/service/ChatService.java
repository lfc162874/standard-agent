package com.easyai.standardagent.service;

import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.dto.ChatAskRequest;
import com.easyai.standardagent.dto.ChatRagStreamRequest;
import com.easyai.standardagent.vo.ChatAnswerVo;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 基础智能问答服务。
 */
public interface ChatService {

    /**
     * 调用大模型完成问答。
     */
    ChatAnswerVo ask(ChatAskRequest request);

    /**
     * 调用大模型完成流式问答。
     */
    SseEmitter askStream(ChatAskRequest request);

    /**
     * RAG 流式问答（检索增强）。
     */
    SseEmitter ragAskStream(AuthenticatedUser authenticatedUser, ChatRagStreamRequest request);
}
