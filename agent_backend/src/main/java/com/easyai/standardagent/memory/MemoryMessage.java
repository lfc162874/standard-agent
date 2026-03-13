package com.easyai.standardagent.memory;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 记忆消息模型。
 * 用于在 MemoryProvider、Service、缓存层之间传递标准化消息结构。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MemoryMessage {

    private String role;

    private String content;

    private Integer tokenCount;

    private LocalDateTime createTime;
}

