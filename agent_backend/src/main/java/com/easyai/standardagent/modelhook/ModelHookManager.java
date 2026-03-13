package com.easyai.standardagent.modelhook;

import com.easyai.standardagent.ai.ModelGateway;
import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.exception.BusinessException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.function.Consumer;

/**
 * ModelHook 调度器。
 * 统一执行 before -> model call -> after 生命周期。
 */
@Component
public class ModelHookManager {

    private final ModelGateway modelGateway;
    private final List<ModelHook> modelHooks;

    public ModelHookManager(ModelGateway modelGateway, ObjectProvider<ModelHook> modelHookProvider) {
        this.modelGateway = modelGateway;
        this.modelHooks = modelHookProvider.orderedStream().toList();
    }

    /**
     * 执行完整模型调用生命周期并返回上下文结果。
     */
    public ModelHookContext generate(ModelHookContext requestContext) {
        ModelHookContext context = applyBeforeHooks(requestContext);
        ensurePrompt(context);

        String answer = modelGateway.generate(context.getPrompt(), context.getModelName());
        context.setAssistantMessage(answer);

        applyAfterHooks(context);
        return context;
    }

    /**
     * 执行流式模型调用生命周期并返回最终上下文结果。
     */
    public ModelHookContext generateStream(ModelHookContext requestContext, Consumer<String> chunkConsumer) {
        ModelHookContext context = applyBeforeHooks(requestContext);
        ensurePrompt(context);

        Consumer<String> safeChunkConsumer = chunkConsumer == null ? chunk -> {
        } : chunkConsumer;
        StringBuilder answerBuilder = new StringBuilder();
        modelGateway.generateStream(context.getPrompt(), context.getModelName(), chunk -> {
            if (!StringUtils.hasLength(chunk)) {
                return;
            }
            answerBuilder.append(chunk);
            safeChunkConsumer.accept(chunk);
        });

        context.setAssistantMessage(answerBuilder.toString());
        applyAfterHooks(context);
        return context;
    }

    private ModelHookContext applyBeforeHooks(ModelHookContext requestContext) {
        ModelHookContext context = requestContext == null ? new ModelHookContext() : requestContext;

        for (ModelHook modelHook : modelHooks) {
            ModelHookContext afterBefore = modelHook.before(context);
            if (afterBefore == null) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "ModelHook.before() 返回空上下文");
            }
            context = afterBefore;
        }
        return context;
    }

    private void ensurePrompt(ModelHookContext context) {
        if (!StringUtils.hasText(context.getPrompt())) {
            if (StringUtils.hasText(context.getUserMessage())) {
                context.setPrompt(context.getUserMessage());
            } else {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模型调用缺少 prompt");
            }
        }
    }

    private void applyAfterHooks(ModelHookContext context) {
        for (int i = modelHooks.size() - 1; i >= 0; i--) {
            modelHooks.get(i).after(context);
        }
    }
}
