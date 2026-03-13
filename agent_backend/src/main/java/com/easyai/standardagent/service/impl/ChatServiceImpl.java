package com.easyai.standardagent.service.impl;

import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.domain.Conversation;
import com.easyai.standardagent.domain.SysUser;
import com.easyai.standardagent.dto.ChatAskRequest;
import com.easyai.standardagent.dto.ChatRagStreamRequest;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.modelhook.ModelHookContext;
import com.easyai.standardagent.modelhook.ModelHookManager;
import com.easyai.standardagent.rag.RagReference;
import com.easyai.standardagent.repository.ConversationRepository;
import com.easyai.standardagent.repository.SysUserRepository;
import com.easyai.standardagent.service.ChatService;
import com.easyai.standardagent.vo.ChatAnswerVo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * 基础智能问答业务实现。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChatServiceImpl implements ChatService {

    private final ModelHookManager modelHookManager;
    private final ConversationRepository conversationRepository;
    private final SysUserRepository sysUserRepository;

    /**
     * 按问答场景拼装提示词并调用模型。
     */
    @Override
    public ChatAnswerVo ask(ChatAskRequest request) {
        String question = request.question().trim();
        String prompt = buildPrompt(question);

        ModelHookContext resultContext = modelHookManager.generate(ModelHookContext.builder()
            .userMessage(question)
            .prompt(prompt)
            .build());
        String answer = resultContext.getAssistantMessage();
        if (!StringUtils.hasText(answer)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模型未返回有效内容");
        }
        return new ChatAnswerVo(question, answer);
    }

    /**
     * 流式问答：通过 SSE 实时向前端推送模型输出。
     */
    @Override
    public SseEmitter askStream(ChatAskRequest request) {
        String question = request.question().trim();
        String prompt = buildPrompt(question);
        SseEmitter emitter = new SseEmitter(0L);

        CompletableFuture.runAsync(() -> {
            try {
                sendEvent(emitter, "start", Map.of("question", question));
                modelHookManager.generateStream(ModelHookContext.builder()
                    .userMessage(question)
                    .prompt(prompt)
                    .build(), chunk ->
                    sendEvent(emitter, "delta", Map.of("content", chunk))
                );
                sendEvent(emitter, "end", Map.of("done", true));
            } catch (Exception ex) {
                log.error("流式问答推送失败", ex);
                sendEventQuietly(emitter, "error", Map.of("message", buildErrorMessage(ex)));
            } finally {
                emitter.complete();
            }
        });

        return emitter;
    }

    /**
     * RAG 流式问答：在 BEFORE_MODEL 生命周期执行检索增强，并流式输出模型结果。
     */
    @Override
    public SseEmitter ragAskStream(AuthenticatedUser authenticatedUser, ChatRagStreamRequest request) {
        String question = request.question().trim();
        Long conversationId = request.conversationId();
        String resolvedModelName = null;
        if (conversationId != null) {
            SysUser user = requireAuthenticatedUser(authenticatedUser);
            Conversation conversation = requireConversation(user.getId(), conversationId);
            resolvedModelName = conversation.getModelName();
        }
        final String modelName = resolvedModelName;
        SseEmitter emitter = new SseEmitter(0L);

        CompletableFuture.runAsync(() -> {
            try {
                // Map.of 不允许 null 值，topK 为空时使用可空 Map 避免触发 NPE。
                Map<String, Object> startPayload = new LinkedHashMap<>();
                startPayload.put("question", question);
                if (request.topK() != null) {
                    startPayload.put("topK", request.topK());
                }
                sendEvent(emitter, "start", startPayload);

                ModelHookContext resultContext = modelHookManager.generateStream(ModelHookContext.builder()
                    .conversationId(conversationId)
                    .modelName(modelName)
                    .userMessage(question)
                    .ragEnabled(true)
                    .ragTopK(request.topK())
                    .build(), chunk -> sendEvent(emitter, "delta", Map.of("content", chunk)));

                String answer = resultContext.getAssistantMessage();
                if (!StringUtils.hasText(answer)) {
                    throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模型未返回有效内容");
                }

                List<RagReference> references = resultContext.getRagReferences() == null
                    ? List.of()
                    : resultContext.getRagReferences();
                // 仅当存在可返回引用时才发送 references 事件，避免前端渲染“空引用块”。
                if (!references.isEmpty()) {
                    sendEvent(emitter, "references", Map.of("references", references));
                }
                sendEvent(emitter, "end", Map.of(
                    "done", true,
                    "referenceCount", references.size()
                ));
            } catch (Exception ex) {
                log.error("RAG 流式问答推送失败", ex);
                sendEventQuietly(emitter, "error", Map.of("message", buildErrorMessage(ex)));
            } finally {
                emitter.complete();
            }
        });

        return emitter;
    }

    private SysUser requireAuthenticatedUser(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null || authenticatedUser.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        SysUser user = sysUserRepository.selectById(authenticatedUser.getUserId());
        if (user == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "用户不存在");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "用户已禁用");
        }
        return user;
    }

    private Conversation requireConversation(Long userId, Long conversationId) {
        Conversation conversation = conversationRepository.selectOne(
            new LambdaQueryWrapper<Conversation>()
                .eq(Conversation::getId, conversationId)
                .eq(Conversation::getUserId, userId)
                .eq(Conversation::getDeleted, 0)
        );
        if (conversation == null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "会话不存在或无权限访问");
        }
        return conversation;
    }

    /**
     * 统一构建问答提示词，保证普通问答与流式问答提示一致。
     */
    private String buildPrompt(String question) {
        return """
            你是Easy标准智能体的问答助手。
            请基于用户问题给出准确、简洁、可执行的回答。
            当信息不足时，请明确说明并给出下一步建议。
            用户问题：%s
            """.formatted(question);
    }

    /**
     * SSE 事件发送。
     */
    private void sendEvent(SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (IOException ex) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "SSE 输出失败：" + ex.getMessage());
        }
    }

    /**
     * 异常情况下尽力发送 error 事件，不因二次异常中断 finally 清理。
     */
    private void sendEventQuietly(SseEmitter emitter, String eventName, Object data) {
        try {
            sendEvent(emitter, eventName, data);
        } catch (Exception ignore) {
            log.debug("SSE error 事件发送失败，忽略。event={}", eventName);
        }
    }

    /**
     * 统一构造可返回给前端的错误消息。
     */
    private String buildErrorMessage(Exception ex) {
        if (ex == null || ex.getMessage() == null || ex.getMessage().isBlank()) {
            return "模型流式调用失败";
        }
        return ex.getMessage();
    }
}
