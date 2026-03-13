package com.easyai.standardagent.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.domain.AgentFile;
import com.easyai.standardagent.domain.Conversation;
import com.easyai.standardagent.domain.ConversationFileRel;
import com.easyai.standardagent.domain.ConversationMessage;
import com.easyai.standardagent.domain.SysUser;
import com.easyai.standardagent.dto.ConversationChatRequest;
import com.easyai.standardagent.dto.ConversationCreateRequest;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.fileparse.FileParseStatus;
import com.easyai.standardagent.memory.MemoryMessage;
import com.easyai.standardagent.modelhook.ModelHookContext;
import com.easyai.standardagent.modelhook.ModelHookManager;
import com.easyai.standardagent.repository.AgentFileRepository;
import com.easyai.standardagent.repository.ConversationFileRelRepository;
import com.easyai.standardagent.repository.ConversationMessageRepository;
import com.easyai.standardagent.repository.ConversationRepository;
import com.easyai.standardagent.repository.SysUserRepository;
import com.easyai.standardagent.service.ConversationService;
import com.easyai.standardagent.vo.ConversationChatVo;
import com.easyai.standardagent.vo.ConversationCreateVo;
import com.easyai.standardagent.vo.ConversationDetailVo;
import com.easyai.standardagent.vo.ConversationMessageVo;
import com.easyai.standardagent.vo.ConversationRelatedFileVo;
import com.easyai.standardagent.vo.ConversationSummaryVo;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/**
 * 会话与长期记忆业务实现。
 */
@Service
@RequiredArgsConstructor
public class ConversationServiceImpl implements ConversationService {

    private static final String DEFAULT_CONVERSATION_TITLE = "新会话";

    private final ConversationRepository conversationRepository;
    private final ConversationMessageRepository conversationMessageRepository;
    private final ConversationFileRelRepository conversationFileRelRepository;
    private final AgentFileRepository agentFileRepository;
    private final SysUserRepository sysUserRepository;
    private final ModelHookManager modelHookManager;

    @Value("${spring.ai.dashscope.chat.options.model:qwen3.5-plus}")
    private String defaultModelName;

    @Override
    @Transactional
    public ConversationCreateVo create(AuthenticatedUser authenticatedUser, ConversationCreateRequest request) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        LocalDateTime now = LocalDateTime.now();

        String title = StringUtils.hasText(request.title()) ? request.title().trim() : DEFAULT_CONVERSATION_TITLE;
        String modelName = StringUtils.hasText(request.modelName()) ? request.modelName().trim() : defaultModelName;

        Conversation conversation = new Conversation();
        conversation.setUserId(user.getId());
        conversation.setTitle(title);
        conversation.setModelName(modelName);
        conversation.setCreateTime(now);
        conversation.setUpdateTime(now);
        conversation.setDeleted(0);
        conversationRepository.insert(conversation);

        return new ConversationCreateVo(conversation.getId(), conversation.getTitle(), conversation.getModelName(), now);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ConversationSummaryVo> list(AuthenticatedUser authenticatedUser) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        List<Conversation> conversations = conversationRepository.selectList(
            new LambdaQueryWrapper<Conversation>()
                .eq(Conversation::getUserId, user.getId())
                .eq(Conversation::getDeleted, 0)
                .orderByDesc(Conversation::getUpdateTime)
                .orderByDesc(Conversation::getId)
        );

        List<ConversationSummaryVo> result = new ArrayList<>(conversations.size());
        for (Conversation conversation : conversations) {
            result.add(new ConversationSummaryVo(
                conversation.getId(),
                conversation.getTitle(),
                conversation.getModelName(),
                conversation.getUpdateTime()
            ));
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public ConversationDetailVo detail(AuthenticatedUser authenticatedUser, Long conversationId) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        Conversation conversation = requireConversation(user.getId(), conversationId);

        List<ConversationMessage> messageRows = conversationMessageRepository.selectList(
            new LambdaQueryWrapper<ConversationMessage>()
                .eq(ConversationMessage::getConversationId, conversationId)
                .orderByAsc(ConversationMessage::getCreateTime)
                .orderByAsc(ConversationMessage::getId)
        );

        List<ConversationMessageVo> messages = new ArrayList<>(messageRows.size());
        for (ConversationMessage row : messageRows) {
            messages.add(new ConversationMessageVo(
                row.getId(),
                row.getRole(),
                row.getContent(),
                row.getTokenCount(),
                row.getCreateTime()
            ));
        }
        List<ConversationRelatedFileVo> files = listConversationRelatedFiles(conversation.getId(), user.getId());

        return new ConversationDetailVo(
            conversation.getId(),
            conversation.getTitle(),
            conversation.getModelName(),
            conversation.getUpdateTime(),
            messages,
            files
        );
    }

    @Override
    @Transactional
    public ConversationChatVo chat(
        AuthenticatedUser authenticatedUser,
        Long conversationId,
        ConversationChatRequest request
    ) {
        SysUser user = requireAuthenticatedUser(authenticatedUser);
        Conversation conversation = requireConversation(user.getId(), conversationId);
        String userMessage = request.message().trim();

        // 通过 ModelHook 统一管理模型调用前后的记忆生命周期。
        ModelHookContext hookRequest = ModelHookContext.builder()
            .conversationId(conversationId)
            .modelName(conversation.getModelName())
            .systemPrompt("你是Easy标准智能体的问答助手。")
            .rolePrompt("请基于上下文给出准确、简洁、可执行的回答。当信息不足时请明确说明并给出下一步建议。")
            .userMessage(userMessage)
            .build();
        ModelHookContext hookResult = modelHookManager.generate(hookRequest);
        String answer = hookResult.getAssistantMessage();
        List<MemoryMessage> memoryMessages = hookResult.getMemoryMessages();

        if (!StringUtils.hasText(answer)) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模型未返回有效内容");
        }
        LocalDateTime now = LocalDateTime.now();

        UpdateWrapper<Conversation> conversationUpdate = new UpdateWrapper<Conversation>()
            .eq("id", conversation.getId())
            .eq("user_id", user.getId())
            .eq("deleted", 0)
            .set("update_time", now);

        if (shouldAutoSetTitle(conversation, memoryMessages, userMessage)) {
            String autoTitle = buildConversationTitle(userMessage);
            conversationUpdate.set("title", autoTitle);
            conversation.setTitle(autoTitle);
        }

        conversationRepository.update(null, conversationUpdate);
        conversation.setUpdateTime(now);

        return new ConversationChatVo(conversationId, answer, conversation.getModelName(), now);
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

    private boolean shouldAutoSetTitle(Conversation conversation, List<MemoryMessage> memoryMessages, String userMessage) {
        if (!StringUtils.hasText(userMessage)) {
            return false;
        }
        boolean firstRound = memoryMessages == null || memoryMessages.isEmpty();
        boolean defaultTitle = !StringUtils.hasText(conversation.getTitle())
            || DEFAULT_CONVERSATION_TITLE.equals(conversation.getTitle().trim());
        return firstRound && defaultTitle;
    }

    private String buildConversationTitle(String userMessage) {
        String compact = userMessage.replaceAll("\\s+", " ").trim();
        if (compact.length() <= 30) {
            return compact;
        }
        return compact.substring(0, 30) + "...";
    }

    /**
     * 查询会话关联文件并组装详情结果。
     * 仅返回当前用户可访问且未删除的文件，避免越权返回其他用户文件信息。
     */
    private List<ConversationRelatedFileVo> listConversationRelatedFiles(Long conversationId, Long userId) {
        List<ConversationFileRel> relationRows = conversationFileRelRepository.selectList(
            new LambdaQueryWrapper<ConversationFileRel>()
                .eq(ConversationFileRel::getConversationId, conversationId)
                .eq(ConversationFileRel::getIsDeleted, 0)
                .orderByDesc(ConversationFileRel::getUpdatedAt)
                .orderByDesc(ConversationFileRel::getId)
        );
        if (relationRows.isEmpty()) {
            return List.of();
        }

        // 先按关联顺序收集去重后的文件ID，减少后续查询体积。
        LinkedHashSet<Long> fileIdSet = new LinkedHashSet<>();
        for (ConversationFileRel relation : relationRows) {
            if (relation != null && relation.getFileId() != null) {
                fileIdSet.add(relation.getFileId());
            }
        }
        if (fileIdSet.isEmpty()) {
            return List.of();
        }
        List<Long> fileIds = new ArrayList<>(fileIdSet);

        List<AgentFile> fileRows = agentFileRepository.selectList(
            new LambdaQueryWrapper<AgentFile>()
                .in(AgentFile::getId, fileIds)
                .eq(AgentFile::getUploadUserId, userId)
                .eq(AgentFile::getIsDeleted, 0)
        );
        if (fileRows.isEmpty()) {
            return List.of();
        }

        Map<Long, AgentFile> fileMap = new HashMap<>(fileRows.size() * 2);
        for (AgentFile file : fileRows) {
            if (file != null && file.getId() != null) {
                fileMap.put(file.getId(), file);
            }
        }

        List<ConversationRelatedFileVo> result = new ArrayList<>();
        for (ConversationFileRel relation : relationRows) {
            if (relation == null || relation.getFileId() == null) {
                continue;
            }
            AgentFile file = fileMap.remove(relation.getFileId());
            if (file == null) {
                continue;
            }
            FileParseStatus parseStatus = FileParseStatus.fromCode(file.getParseStatus());
            result.add(new ConversationRelatedFileVo(
                file.getId(),
                file.getFileName(),
                file.getFileType(),
                file.getFileSize(),
                file.getParseStatus(),
                parseStatus.desc(),
                relation.getBindSource(),
                relation.getUpdatedAt() != null ? relation.getUpdatedAt() : relation.getCreatedAt()
            ));
        }
        return result;
    }
}
