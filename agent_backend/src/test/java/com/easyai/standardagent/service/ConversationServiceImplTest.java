package com.easyai.standardagent.service;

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
import com.easyai.standardagent.memory.MemoryMessage;
import com.easyai.standardagent.modelhook.ModelHookContext;
import com.easyai.standardagent.modelhook.ModelHookManager;
import com.easyai.standardagent.repository.AgentFileRepository;
import com.easyai.standardagent.repository.ConversationFileRelRepository;
import com.easyai.standardagent.repository.ConversationMessageRepository;
import com.easyai.standardagent.repository.ConversationRepository;
import com.easyai.standardagent.repository.SysUserRepository;
import com.easyai.standardagent.service.impl.ConversationServiceImpl;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 会话服务单元测试。
 */
class ConversationServiceImplTest {

    private final ConversationRepository conversationRepository = Mockito.mock(ConversationRepository.class);
    private final ConversationMessageRepository conversationMessageRepository = Mockito.mock(ConversationMessageRepository.class);
    private final ConversationFileRelRepository conversationFileRelRepository = Mockito.mock(ConversationFileRelRepository.class);
    private final AgentFileRepository agentFileRepository = Mockito.mock(AgentFileRepository.class);
    private final SysUserRepository sysUserRepository = Mockito.mock(SysUserRepository.class);
    private final ModelHookManager modelHookManager = Mockito.mock(ModelHookManager.class);

    private final ConversationServiceImpl conversationService = new ConversationServiceImpl(
        conversationRepository,
        conversationMessageRepository,
        conversationFileRelRepository,
        agentFileRepository,
        sysUserRepository,
        modelHookManager
    );

    ConversationServiceImplTest() {
        ReflectionTestUtils.setField(conversationService, "defaultModelName", "qwen3.5-plus");
    }

    @Test
    void shouldCreateConversationSuccessfully() {
        SysUser user = new SysUser(1L, "tom", "pwd", "Tom", "USER", 1, null, null, null);
        Mockito.when(sysUserRepository.selectById(1L)).thenReturn(user);

        var result = conversationService.create(
            new AuthenticatedUser(1L, "tom", "USER"),
            new ConversationCreateRequest("质量管理讨论", null)
        );

        Assertions.assertEquals("质量管理讨论", result.title());
        Assertions.assertEquals("qwen3.5-plus", result.modelName());
        Mockito.verify(conversationRepository).insert(Mockito.any(Conversation.class));
    }

    @Test
    void shouldChatWithModelHookSuccessfully() {
        SysUser user = new SysUser(1L, "tom", "pwd", "Tom", "USER", 1, null, null, null);
        Conversation conversation = new Conversation(2L, 1L, "新会话", "qwen3.5-plus", null, null, 0);

        Mockito.when(sysUserRepository.selectById(1L)).thenReturn(user);
        Mockito.when(conversationRepository.selectOne(Mockito.any())).thenReturn(conversation);
        List<MemoryMessage> memoryMessages = List.of(
            new MemoryMessage("user", "上一轮问题", 3, LocalDateTime.now())
        );
        Mockito.when(modelHookManager.generate(Mockito.any())).thenReturn(
            ModelHookContext.builder()
                .assistantMessage("这是当前回答")
                .memoryMessages(memoryMessages)
                .build()
        );

        var result = conversationService.chat(
            new AuthenticatedUser(1L, "tom", "USER"),
            2L,
            new ConversationChatRequest("这一轮问题")
        );

        Assertions.assertEquals(2L, result.conversationId());
        Assertions.assertEquals("这是当前回答", result.answer());
        Mockito.verify(modelHookManager).generate(Mockito.argThat(context ->
            context != null
                && Long.valueOf(2L).equals(context.getConversationId())
                && "qwen3.5-plus".equals(context.getModelName())
                && "这一轮问题".equals(context.getUserMessage())
        ));
    }

    @Test
    void shouldAutoSetTitleOnFirstRound() {
        SysUser user = new SysUser(1L, "tom", "pwd", "Tom", "USER", 1, null, null, null);
        Conversation conversation = new Conversation(2L, 1L, "新会话", "qwen3.5-plus", null, null, 0);

        Mockito.when(sysUserRepository.selectById(1L)).thenReturn(user);
        Mockito.when(conversationRepository.selectOne(Mockito.any())).thenReturn(conversation);
        Mockito.when(modelHookManager.generate(Mockito.any())).thenReturn(
            ModelHookContext.builder()
                .assistantMessage("这是当前回答")
                .memoryMessages(List.of())
                .build()
        );

        conversationService.chat(
            new AuthenticatedUser(1L, "tom", "USER"),
            2L,
            new ConversationChatRequest("如何建设医疗器械企业质量管理体系")
        );

        Assertions.assertEquals("如何建设医疗器械企业质量管理体系", conversation.getTitle());
        Mockito.verify(conversationRepository).update(Mockito.isNull(), Mockito.any());
    }

    @Test
    void shouldReturnConversationDetailWithRelatedFiles() {
        SysUser user = new SysUser(1L, "tom", "pwd", "Tom", "USER", 1, null, null, null);
        Conversation conversation = new Conversation(2L, 1L, "新会话", "qwen3.5-plus", null, LocalDateTime.now(), 0);
        ConversationMessage message = new ConversationMessage(11L, 2L, "assistant", "这是回复", 6, LocalDateTime.now());
        ConversationFileRel relation = new ConversationFileRel(
            7L,
            2L,
            1001L,
            "AGENT_QUERY",
            LocalDateTime.now().minusMinutes(3),
            LocalDateTime.now().minusMinutes(1),
            0
        );
        AgentFile file = new AgentFile(
            1001L,
            "标准A.pdf",
            "pdf",
            "https://oss-example/standards/a.pdf",
            2048L,
            1L,
            "Tom",
            LocalDateTime.now().minusHours(1),
            2,
            "PARSE_123",
            null,
            LocalDateTime.now().minusMinutes(10),
            LocalDateTime.now().minusHours(1),
            LocalDateTime.now().minusMinutes(10),
            0
        );

        Mockito.when(sysUserRepository.selectById(1L)).thenReturn(user);
        Mockito.when(conversationRepository.selectOne(Mockito.any())).thenReturn(conversation);
        Mockito.when(conversationMessageRepository.selectList(Mockito.any())).thenReturn(List.of(message));
        Mockito.when(conversationFileRelRepository.selectList(Mockito.any())).thenReturn(List.of(relation));
        Mockito.when(agentFileRepository.selectList(Mockito.any())).thenReturn(List.of(file));

        var detail = conversationService.detail(new AuthenticatedUser(1L, "tom", "USER"), 2L);

        Assertions.assertEquals(2L, detail.id());
        Assertions.assertEquals(1, detail.messages().size());
        Assertions.assertEquals("这是回复", detail.messages().get(0).content());
        Assertions.assertEquals(1, detail.files().size());
        Assertions.assertEquals(1001L, detail.files().get(0).fileId());
        Assertions.assertEquals("标准A.pdf", detail.files().get(0).fileName());
        Assertions.assertEquals("解析成功", detail.files().get(0).parseStatusName());
    }

    @Test
    void shouldThrowWhenConversationNotFound() {
        SysUser user = new SysUser(1L, "tom", "pwd", "Tom", "USER", 1, null, null, null);
        Mockito.when(sysUserRepository.selectById(1L)).thenReturn(user);
        Mockito.when(conversationRepository.selectOne(Mockito.any())).thenReturn(null);

        BusinessException ex = Assertions.assertThrows(
            BusinessException.class,
            () -> conversationService.chat(
                new AuthenticatedUser(1L, "tom", "USER"),
                99L,
                new ConversationChatRequest("hello")
            )
        );

        Assertions.assertEquals(ErrorCode.BUSINESS_ERROR.getCode(), ex.getCode());
    }
}
