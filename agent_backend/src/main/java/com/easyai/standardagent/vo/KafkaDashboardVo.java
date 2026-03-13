package com.easyai.standardagent.vo;

import java.util.List;

/**
 * Kafka Dashboard 概览。
 *
 * @param clusterId 集群ID
 * @param status 集群状态
 * @param brokerCount Broker 数量
 * @param brokerAddresses Broker 地址列表
 * @param topicCount Topic 数量
 * @param consumerGroupCount Consumer Group 数量
 */
public record KafkaDashboardVo(
    String clusterId,
    String status,
    int brokerCount,
    List<String> brokerAddresses,
    long topicCount,
    long consumerGroupCount
) {
}
