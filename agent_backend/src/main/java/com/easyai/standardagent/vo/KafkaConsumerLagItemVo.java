package com.easyai.standardagent.vo;

/**
 * Consumer Lag 详情项。
 *
 * @param topic Topic 名称
 * @param partition 分区号
 * @param consumerOffset 当前消费者位点
 * @param latestOffset 最新位点
 * @param lag 积压量
 */
public record KafkaConsumerLagItemVo(
    String topic,
    int partition,
    long consumerOffset,
    long latestOffset,
    long lag
) {
}
