package com.easyai.standardagent.service;

import com.easyai.standardagent.dto.ChatAskRequest;
import com.easyai.standardagent.modelhook.ModelHookContext;
import com.easyai.standardagent.modelhook.ModelHookManager;
import com.easyai.standardagent.repository.ConversationRepository;
import com.easyai.standardagent.repository.SysUserRepository;
import com.easyai.standardagent.service.impl.ChatServiceImpl;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * 基础问答服务单元测试。
 */
class ChatServiceImplTest {

    private final ModelHookManager modelHookManager = Mockito.mock(ModelHookManager.class);
    private final ConversationRepository conversationRepository = Mockito.mock(ConversationRepository.class);
    private final SysUserRepository sysUserRepository = Mockito.mock(SysUserRepository.class);
    private final ChatServiceImpl chatService = new ChatServiceImpl(
        modelHookManager,
        conversationRepository,
        sysUserRepository
    );

    @Test
    void shouldAskSuccessfully() {
        Mockito.when(modelHookManager.generate(Mockito.any())).thenReturn(
            ModelHookContext.builder().assistantMessage("ISO9001 是质量管理体系标准。").build()
        );

        var result = chatService.ask(new ChatAskRequest("什么是ISO9001"));

        Assertions.assertEquals("什么是ISO9001", result.question());
        Assertions.assertEquals("ISO9001 是质量管理体系标准。", result.answer());
        Mockito.verify(modelHookManager).generate(Mockito.argThat(context ->
            context != null && context.getPrompt() != null && context.getPrompt().contains("用户问题：什么是ISO9001")
        ));
    }

    @Test
    void shouldAskStreamSuccessfully() throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        Mockito.doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            var chunkConsumer = (java.util.function.Consumer<String>) invocation.getArgument(1);
            chunkConsumer.accept("ISO9001 是质量管理体系标准。");
            latch.countDown();
            return ModelHookContext.builder().assistantMessage("ISO9001 是质量管理体系标准。").build();
        }).when(modelHookManager).generateStream(Mockito.argThat(context ->
            context != null && context.getPrompt() != null && context.getPrompt().contains("用户问题：什么是ISO9001")
        ), Mockito.any());

        var emitter = chatService.askStream(new ChatAskRequest("什么是ISO9001"));

        Assertions.assertNotNull(emitter);
        Assertions.assertTrue(latch.await(1, TimeUnit.SECONDS));
        Mockito.verify(modelHookManager).generateStream(Mockito.any(), Mockito.any());
    }
}
