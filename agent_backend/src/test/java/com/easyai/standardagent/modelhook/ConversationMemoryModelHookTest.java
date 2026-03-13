package com.easyai.standardagent.modelhook;

import com.easyai.standardagent.memory.MemoryMessage;
import com.easyai.standardagent.memory.MemoryProvider;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 会话记忆 ModelHook 单元测试。
 */
class ConversationMemoryModelHookTest {

    private final MemoryProvider memoryProvider = Mockito.mock(MemoryProvider.class);
    private final ConversationMemoryModelHook modelHook = new ConversationMemoryModelHook(memoryProvider);

    @Test
    void shouldInjectMemoryAndBuildPromptBeforeModelCall() {
        List<MemoryMessage> historyMessages = List.of(
            new MemoryMessage("user", "上一轮问题", 4, LocalDateTime.now().minusMinutes(2)),
            new MemoryMessage("assistant", "上一轮回答", 4, LocalDateTime.now().minusMinutes(1))
        );
        Mockito.when(memoryProvider.read(100L)).thenReturn(historyMessages);

        ModelHookContext context = ModelHookContext.builder()
            .conversationId(100L)
            .systemPrompt("你是系统助手。")
            .rolePrompt("请给出简明回答。")
            .userMessage("本轮问题")
            .build();

        ModelHookContext result = modelHook.before(context);

        Assertions.assertSame(context, result);
        Assertions.assertEquals(historyMessages, result.getMemoryMessages());
        Assertions.assertNotNull(result.getPrompt());
        Assertions.assertTrue(result.getPrompt().contains("你是系统助手。"));
        Assertions.assertTrue(result.getPrompt().contains("请给出简明回答。"));
        Assertions.assertTrue(result.getPrompt().contains("用户：上一轮问题"));
        Assertions.assertTrue(result.getPrompt().contains("助手：上一轮回答"));
        Assertions.assertTrue(result.getPrompt().contains("当前用户问题：本轮问题"));
        Mockito.verify(memoryProvider).read(100L);
    }

    @Test
    void shouldSkipBeforeWhenConversationIdMissing() {
        ModelHookContext context = ModelHookContext.builder()
            .userMessage("hello")
            .build();

        ModelHookContext result = modelHook.before(context);

        Assertions.assertSame(context, result);
        Mockito.verifyNoInteractions(memoryProvider);
    }

    @Test
    void shouldPersistUserAndAssistantAfterModelCall() {
        ModelHookContext context = ModelHookContext.builder()
            .conversationId(200L)
            .userMessage("用户提问")
            .assistantMessage("模型回答")
            .build();

        modelHook.after(context);

        Mockito.verify(memoryProvider).write(Mockito.eq(200L), Mockito.argThat(messages ->
            messages != null
                && messages.size() == 2
                && "user".equals(messages.get(0).getRole())
                && "用户提问".equals(messages.get(0).getContent())
                && messages.get(0).getTokenCount() != null
                && messages.get(0).getTokenCount() > 0
                && "assistant".equals(messages.get(1).getRole())
                && "模型回答".equals(messages.get(1).getContent())
                && messages.get(1).getTokenCount() != null
                && messages.get(1).getTokenCount() > 0
        ));
    }

    @Test
    void shouldSkipPersistWhenRequiredMessagesMissing() {
        ModelHookContext context = ModelHookContext.builder()
            .conversationId(300L)
            .userMessage("只有用户消息")
            .assistantMessage("")
            .build();

        modelHook.after(context);

        Mockito.verifyNoInteractions(memoryProvider);
    }

    @Test
    void shouldKeepPresetPromptAndMergeMemoryPrefix() {
        List<MemoryMessage> historyMessages = List.of(
            new MemoryMessage("user", "历史问题", 4, LocalDateTime.now().minusMinutes(2)),
            new MemoryMessage("assistant", "历史回答", 4, LocalDateTime.now().minusMinutes(1))
        );
        Mockito.when(memoryProvider.read(500L)).thenReturn(historyMessages);

        ModelHookContext context = ModelHookContext.builder()
            .conversationId(500L)
            .userMessage("本轮问题")
            .prompt("这是业务方预置Prompt")
            .build();

        ModelHookContext result = modelHook.before(context);

        Assertions.assertSame(context, result);
        Assertions.assertTrue(result.getPrompt().contains("这是业务方预置Prompt"));
        Assertions.assertTrue(result.getPrompt().contains("历史问题"));
        Assertions.assertTrue(result.getPrompt().contains("历史回答"));
    }
}
