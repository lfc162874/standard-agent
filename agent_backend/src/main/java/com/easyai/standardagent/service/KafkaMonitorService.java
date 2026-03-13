package com.easyai.standardagent.service;

import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.vo.KafkaConsumerGroupPageVo;
import com.easyai.standardagent.vo.KafkaConsumerLagSummaryVo;
import com.easyai.standardagent.vo.KafkaDashboardVo;
import com.easyai.standardagent.vo.KafkaTopicDetailVo;
import com.easyai.standardagent.vo.KafkaTopicMessagePageVo;
import com.easyai.standardagent.vo.KafkaTopicPageVo;

/**
 * Kafka 监控服务。
 * 仅提供只读查询能力，不涉及任何 Topic/Offset 修改。
 */
public interface KafkaMonitorService {

    /**
     * 查询 Kafka Dashboard 概览信息。
     */
    KafkaDashboardVo dashboard(AuthenticatedUser authenticatedUser);

    /**
     * 分页查询 Topic 列表。
     */
    KafkaTopicPageVo listTopics(AuthenticatedUser authenticatedUser, Integer pageNo, Integer pageSize, String keyword);

    /**
     * 查询 Topic 详情。
     */
    KafkaTopicDetailVo topicDetail(AuthenticatedUser authenticatedUser, String topicName);

    /**
     * 分页查询 Consumer Group 列表。
     */
    KafkaConsumerGroupPageVo listConsumerGroups(
        AuthenticatedUser authenticatedUser,
        Integer pageNo,
        Integer pageSize,
        String keyword
    );

    /**
     * 查询指定 Consumer Group 的 Lag 明细。
     */
    KafkaConsumerLagSummaryVo consumerGroupLags(AuthenticatedUser authenticatedUser, String groupId, String topic);

    /**
     * 查询 Topic 最近消息。
     */
    KafkaTopicMessagePageVo recentMessages(
        AuthenticatedUser authenticatedUser,
        String topic,
        Integer limit,
        Integer partition
    );
}
