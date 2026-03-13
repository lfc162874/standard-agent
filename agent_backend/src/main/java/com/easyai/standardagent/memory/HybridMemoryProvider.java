package com.easyai.standardagent.memory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.easyai.standardagent.domain.ConversationMessage;
import com.easyai.standardagent.repository.ConversationMessageRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 长期记忆提供者实现。
 * 读取策略：Redis 优先，MySQL 回源。
 * 写入策略：先写 MySQL，再刷新 Redis。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HybridMemoryProvider implements MemoryProvider {

    private static final String CACHE_KEY_PREFIX = "chat:memory:";

    private final ConversationMessageRepository conversationMessageRepository;
    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    @Value("${agent.memory.max-messages:20}")
    private Integer maxMessages;

    @Value("${agent.memory.redis-ttl-minutes:30}")
    private Long redisTtlMinutes;

    @Value("${agent.memory.max-context-tokens:6000}")
    private Integer maxContextTokens;

    @Override
    public List<MemoryMessage> read(Long conversationId) {
        if (conversationId == null) {
            return List.of();
        }

        List<MemoryMessage> cachedMessages = readFromCache(conversationId);
        if (cachedMessages != null) {
            return applyTokenLimit(cachedMessages);
        }

        List<MemoryMessage> dbMessages = loadLatestMessagesFromDb(conversationId);
        writeCache(conversationId, dbMessages);
        return applyTokenLimit(dbMessages);
    }

    @Override
    public void write(Long conversationId, List<MemoryMessage> messages) {
        if (conversationId == null || CollectionUtils.isEmpty(messages)) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        for (MemoryMessage memoryMessage : messages) {
            if (memoryMessage == null || !StringUtils.hasText(memoryMessage.getContent())) {
                continue;
            }
            ConversationMessage conversationMessage = new ConversationMessage();
            conversationMessage.setConversationId(conversationId);
            conversationMessage.setRole(memoryMessage.getRole());
            conversationMessage.setContent(memoryMessage.getContent());
            conversationMessage.setTokenCount(resolveTokenCount(memoryMessage));
            conversationMessage.setCreateTime(memoryMessage.getCreateTime() == null ? now : memoryMessage.getCreateTime());
            conversationMessageRepository.insert(conversationMessage);
        }

        // 每次写入后刷新缓存，确保 Redis 与 MySQL 的最近消息窗口一致。
        List<MemoryMessage> latestMessages = loadLatestMessagesFromDb(conversationId);
        writeCache(conversationId, latestMessages);
    }

    private List<MemoryMessage> readFromCache(Long conversationId) {
        String key = buildCacheKey(conversationId);
        String cacheValue;
        try {
            cacheValue = stringRedisTemplate.opsForValue().get(key);
        } catch (Exception ex) {
            log.warn("读取 Redis 记忆缓存失败，回退到 MySQL。conversationId={}", conversationId, ex);
            return null;
        }

        if (!StringUtils.hasText(cacheValue)) {
            return null;
        }

        try {
            List<MemoryMessage> messages = objectMapper.readValue(cacheValue, new TypeReference<>() {
            });
            return trimByCount(messages);
        } catch (Exception ex) {
            log.warn("解析 Redis 记忆缓存失败，清理异常缓存。conversationId={}", conversationId, ex);
            safeDeleteCache(key);
            return null;
        }
    }

    private void writeCache(Long conversationId, List<MemoryMessage> messages) {
        String key = buildCacheKey(conversationId);
        List<MemoryMessage> normalizedMessages = trimByCount(messages);
        try {
            String cacheValue = objectMapper.writeValueAsString(normalizedMessages);
            stringRedisTemplate.opsForValue().set(key, cacheValue, Duration.ofMinutes(redisTtlMinutes));
        } catch (Exception ex) {
            log.warn("写入 Redis 记忆缓存失败。conversationId={}", conversationId, ex);
        }
    }

    private List<MemoryMessage> loadLatestMessagesFromDb(Long conversationId) {
        int limit = Math.max(1, maxMessages);
        List<ConversationMessage> dbRows = conversationMessageRepository.selectList(
            new LambdaQueryWrapper<ConversationMessage>()
                .eq(ConversationMessage::getConversationId, conversationId)
                .orderByDesc(ConversationMessage::getCreateTime)
                .orderByDesc(ConversationMessage::getId)
                .last("limit " + limit)
        );

        List<MemoryMessage> messages = new ArrayList<>();
        for (ConversationMessage row : dbRows) {
            MemoryMessage message = new MemoryMessage(
                row.getRole(),
                row.getContent(),
                row.getTokenCount(),
                row.getCreateTime()
            );
            messages.add(message);
        }
        Collections.reverse(messages);
        return messages;
    }

    private List<MemoryMessage> applyTokenLimit(List<MemoryMessage> messages) {
        if (CollectionUtils.isEmpty(messages)) {
            return List.of();
        }

        int tokenLimit = Math.max(1, maxContextTokens);
        ArrayDeque<MemoryMessage> result = new ArrayDeque<>();
        int tokenSum = 0;

        for (int i = messages.size() - 1; i >= 0; i--) {
            MemoryMessage message = messages.get(i);
            if (message == null || !StringUtils.hasText(message.getContent())) {
                continue;
            }

            int tokenCount = resolveTokenCount(message);
            if (!result.isEmpty() && tokenSum + tokenCount > tokenLimit) {
                break;
            }
            result.addFirst(message);
            tokenSum += tokenCount;
        }

        if (result.isEmpty()) {
            MemoryMessage lastMessage = messages.get(messages.size() - 1);
            if (lastMessage != null) {
                result.add(lastMessage);
            }
        }

        return new ArrayList<>(result);
    }

    private int resolveTokenCount(MemoryMessage message) {
        if (message.getTokenCount() != null && message.getTokenCount() > 0) {
            return message.getTokenCount();
        }
        return estimateTokenCount(message.getContent());
    }

    private int estimateTokenCount(String text) {
        if (!StringUtils.hasText(text)) {
            return 1;
        }
        // 中文/英文混合场景下采用保守估算，避免上下文过长。
        int chars = text.codePointCount(0, text.length());
        return Math.max(1, chars / 2);
    }

    private List<MemoryMessage> trimByCount(List<MemoryMessage> messages) {
        if (CollectionUtils.isEmpty(messages)) {
            return List.of();
        }
        int limit = Math.max(1, maxMessages);
        if (messages.size() <= limit) {
            return new ArrayList<>(messages);
        }
        return new ArrayList<>(messages.subList(messages.size() - limit, messages.size()));
    }

    private String buildCacheKey(Long conversationId) {
        return CACHE_KEY_PREFIX + conversationId;
    }

    private void safeDeleteCache(String key) {
        try {
            stringRedisTemplate.delete(key);
        } catch (Exception ignore) {
            log.debug("删除异常 Redis 记忆缓存失败。key={}", key);
        }
    }
}

