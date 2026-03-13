package com.easyai.standardagent.vo;

import java.time.LocalDateTime;

/**
 * Topic 最近消息项。
 *
 * @param offset 位点
 * @param partition 分区号
 * @param key 消息Key
 * @param value 消息Value
 * @param timestamp 消息时间
 */
public record KafkaTopicMessageVo(
    long offset,
    int partition,
    String key,
    String value,
    LocalDateTime timestamp
) {
}
