package com.easyai.standardagent.modelhook;

/**
 * 模型生命周期 Hook。
 * 用于在模型调用前后插入统一逻辑（记忆、审计、统计等）。
 */
public interface ModelHook {

    /**
     * 模型调用前处理。
     */
    ModelHookContext before(ModelHookContext context);

    /**
     * 模型调用后处理。
     */
    void after(ModelHookContext context);
}

