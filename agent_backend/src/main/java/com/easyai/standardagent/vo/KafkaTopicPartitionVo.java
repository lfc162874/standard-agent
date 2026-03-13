package com.easyai.standardagent.vo;

import java.util.List;

/**
 * Topic 分区详情。
 *
 * @param partition 分区号
 * @param leaderId Leader Broker ID
 * @param leaderHost Leader 主机
 * @param leaderPort Leader 端口
 * @param replicaNodeIds 副本节点ID列表
 * @param isrNodeIds ISR 节点ID列表
 */
public record KafkaTopicPartitionVo(
    int partition,
    Integer leaderId,
    String leaderHost,
    Integer leaderPort,
    List<Integer> replicaNodeIds,
    List<Integer> isrNodeIds
) {
}
