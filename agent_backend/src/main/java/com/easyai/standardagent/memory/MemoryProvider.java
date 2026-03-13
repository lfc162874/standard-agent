package com.easyai.standardagent.memory;

import java.util.List;

/**
 * 记忆提供者接口。
 * 负责统一管理对话上下文读取与写入，屏蔽底层存储细节。
 */
public interface MemoryProvider {

    /**
     * 读取指定会话的上下文消息。
     */
    List<MemoryMessage> read(Long conversationId);

    /**
     * 写入会话消息（支持一次写入多条，如 user + assistant）。
     */
    void write(Long conversationId, List<MemoryMessage> messages);
}

