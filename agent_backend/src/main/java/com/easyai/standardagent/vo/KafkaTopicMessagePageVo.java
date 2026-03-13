package com.easyai.standardagent.vo;

import java.util.List;

/**
 * Topic 最近消息查询结果。
 *
 * @param topic Topic 名称
 * @param partition 分区筛选（为空表示全部分区）
 * @param limit 请求条数
 * @param returnedCount 实际返回条数
 * @param records 消息记录
 */
public record KafkaTopicMessagePageVo(
    String topic,
    Integer partition,
    int limit,
    int returnedCount,
    List<KafkaTopicMessageVo> records
) {
}
