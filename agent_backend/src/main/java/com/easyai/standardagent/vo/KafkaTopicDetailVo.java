package com.easyai.standardagent.vo;

import java.util.List;

/**
 * Topic 详情。
 *
 * @param topicName Topic 名称
 * @param partitionCount 分区数量
 * @param replicationFactor 副本因子
 * @param internalTopic 是否内部 Topic
 * @param partitions 分区明细
 */
public record KafkaTopicDetailVo(
    String topicName,
    int partitionCount,
    int replicationFactor,
    boolean internalTopic,
    List<KafkaTopicPartitionVo> partitions
) {
}
