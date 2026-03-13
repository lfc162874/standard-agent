package com.easyai.standardagent.vo;

import java.util.List;

/**
 * Consumer Group Lag 汇总结果。
 *
 * @param groupId 消费组ID
 * @param totalLag 总积压量
 * @param records 积压明细
 */
public record KafkaConsumerLagSummaryVo(
    String groupId,
    long totalLag,
    List<KafkaConsumerLagItemVo> records
) {
}
