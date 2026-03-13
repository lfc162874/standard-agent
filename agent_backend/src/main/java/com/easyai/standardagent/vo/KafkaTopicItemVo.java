package com.easyai.standardagent.vo;

/**
 * Topic 列表项。
 *
 * @param topicName Topic 名称
 * @param partitionCount 分区数量
 * @param replicationFactor 副本因子
 * @param internalTopic 是否内部 Topic
 */
public record KafkaTopicItemVo(
    String topicName,
    int partitionCount,
    int replicationFactor,
    boolean internalTopic
) {
}
