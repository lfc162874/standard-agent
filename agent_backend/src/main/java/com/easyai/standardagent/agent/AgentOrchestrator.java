package com.easyai.standardagent.agent;

/**
 * Agent 调度器接口。
 * 负责统一分发不同任务类型到具体模型/工具链。
 */
public interface AgentOrchestrator {

    String dispatch(String taskType, String input);
}
