package com.easyai.standardagent.modelhook;

import com.easyai.standardagent.ai.ModelGateway;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * ModelHook 调度器单元测试。
 */
class ModelHookManagerTest {

    private final ModelGateway modelGateway = Mockito.mock(ModelGateway.class);
    private final ObjectProvider<ModelHook> modelHookProvider = Mockito.mock(ObjectProvider.class);

    @Test
    void shouldExecuteBeforeAndAfterHooksInLifecycleOrder() {
        ModelHook firstHook = Mockito.mock(ModelHook.class);
        ModelHook secondHook = Mockito.mock(ModelHook.class);
        Mockito.when(modelHookProvider.orderedStream()).thenReturn(Stream.of(firstHook, secondHook));

        ModelHookManager modelHookManager = new ModelHookManager(modelGateway, modelHookProvider);

        ModelHookContext requestContext = ModelHookContext.builder()
            .conversationId(10L)
            .modelName("qwen3-plus")
            .userMessage("你好")
            .build();
        ModelHookContext contextAfterSecondHook = ModelHookContext.builder()
            .conversationId(10L)
            .modelName("qwen3-plus")
            .userMessage("你好")
            .prompt("系统提示 + 历史上下文 + 当前问题")
            .build();

        Mockito.when(firstHook.before(requestContext)).thenReturn(requestContext);
        Mockito.when(secondHook.before(requestContext)).thenReturn(contextAfterSecondHook);
        Mockito.when(modelGateway.generate("系统提示 + 历史上下文 + 当前问题", "qwen3-plus"))
            .thenReturn("这是模型回答");

        ModelHookContext result = modelHookManager.generate(requestContext);

        Assertions.assertEquals("这是模型回答", result.getAssistantMessage());

        InOrder inOrder = Mockito.inOrder(firstHook, secondHook, modelGateway);
        inOrder.verify(firstHook).before(requestContext);
        inOrder.verify(secondHook).before(requestContext);
        inOrder.verify(modelGateway).generate("系统提示 + 历史上下文 + 当前问题", "qwen3-plus");
        inOrder.verify(secondHook).after(Mockito.argThat(context ->
            context != null && "这是模型回答".equals(context.getAssistantMessage())
        ));
        inOrder.verify(firstHook).after(Mockito.argThat(context ->
            context != null && "这是模型回答".equals(context.getAssistantMessage())
        ));
    }

    @Test
    void shouldFallbackToUserMessageAsPrompt() {
        Mockito.when(modelHookProvider.orderedStream()).thenReturn(Stream.empty());
        ModelHookManager modelHookManager = new ModelHookManager(modelGateway, modelHookProvider);

        Mockito.when(modelGateway.generate("请解释 ISO9001", "qwen3.5-plus"))
            .thenReturn("ISO9001 是质量管理体系标准。");
        ModelHookContext requestContext = ModelHookContext.builder()
            .modelName("qwen3.5-plus")
            .userMessage("请解释 ISO9001")
            .build();

        ModelHookContext result = modelHookManager.generate(requestContext);

        Assertions.assertEquals("请解释 ISO9001", result.getPrompt());
        Assertions.assertEquals("ISO9001 是质量管理体系标准。", result.getAssistantMessage());
    }

    @Test
    void shouldThrowWhenHookReturnsNullContext() {
        ModelHook hook = Mockito.mock(ModelHook.class);
        Mockito.when(modelHookProvider.orderedStream()).thenReturn(Stream.of(hook));
        Mockito.when(hook.before(Mockito.any())).thenReturn(null);
        ModelHookManager modelHookManager = new ModelHookManager(modelGateway, modelHookProvider);

        BusinessException exception = Assertions.assertThrows(
            BusinessException.class,
            () -> modelHookManager.generate(ModelHookContext.builder().userMessage("hello").build())
        );

        Assertions.assertEquals(ErrorCode.SYSTEM_ERROR.getCode(), exception.getCode());
    }

    @Test
    void shouldExecuteStreamLifecycleAndAggregateAnswer() {
        ModelHook firstHook = Mockito.mock(ModelHook.class);
        ModelHook secondHook = Mockito.mock(ModelHook.class);
        Mockito.when(modelHookProvider.orderedStream()).thenReturn(Stream.of(firstHook, secondHook));
        ModelHookManager modelHookManager = new ModelHookManager(modelGateway, modelHookProvider);

        ModelHookContext requestContext = ModelHookContext.builder()
            .modelName("qwen3-plus")
            .userMessage("你好")
            .build();
        ModelHookContext contextAfterSecondHook = ModelHookContext.builder()
            .modelName("qwen3-plus")
            .userMessage("你好")
            .prompt("stream prompt")
            .build();

        Mockito.when(firstHook.before(requestContext)).thenReturn(requestContext);
        Mockito.when(secondHook.before(requestContext)).thenReturn(contextAfterSecondHook);
        Mockito.doAnswer(invocation -> {
            @SuppressWarnings("unchecked")
            var chunkConsumer = (java.util.function.Consumer<String>) invocation.getArgument(2);
            chunkConsumer.accept("第一段");
            chunkConsumer.accept("第二段");
            return null;
        }).when(modelGateway).generateStream(Mockito.eq("stream prompt"), Mockito.eq("qwen3-plus"), Mockito.any());

        List<String> streamedChunks = new ArrayList<>();
        ModelHookContext result = modelHookManager.generateStream(requestContext, streamedChunks::add);

        Assertions.assertEquals(List.of("第一段", "第二段"), streamedChunks);
        Assertions.assertEquals("第一段第二段", result.getAssistantMessage());

        InOrder inOrder = Mockito.inOrder(firstHook, secondHook, modelGateway);
        inOrder.verify(firstHook).before(requestContext);
        inOrder.verify(secondHook).before(requestContext);
        inOrder.verify(modelGateway).generateStream(Mockito.eq("stream prompt"), Mockito.eq("qwen3-plus"), Mockito.any());
        inOrder.verify(secondHook).after(Mockito.argThat(context ->
            context != null && "第一段第二段".equals(context.getAssistantMessage())
        ));
        inOrder.verify(firstHook).after(Mockito.argThat(context ->
            context != null && "第一段第二段".equals(context.getAssistantMessage())
        ));
    }
}
