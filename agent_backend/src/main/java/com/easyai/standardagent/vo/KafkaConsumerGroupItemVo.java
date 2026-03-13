package com.easyai.standardagent.vo;

import java.util.List;

/**
 * Consumer Group 列表项。
 *
 * @param groupId 消费组ID
 * @param state 运行状态
 * @param topics 订阅Topic列表
 * @param partitionCount 分区数量
 * @param totalLag 总积压量
 */
public record KafkaConsumerGroupItemVo(
    String groupId,
    String state,
    List<String> topics,
    int partitionCount,
    long totalLag
) {
}
