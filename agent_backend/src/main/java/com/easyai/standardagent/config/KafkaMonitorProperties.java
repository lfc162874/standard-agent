package com.easyai.standardagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Kafka 监控模块配置。
 * 用于集中管理监控接口的权限与性能限制参数。
 */
@Data
@Component
@ConfigurationProperties(prefix = "agent.kafka-monitor")
public class KafkaMonitorProperties {

    /**
     * Topic 列表分页每页最大条数。
     */
    private Integer maxTopicPageSize = 100;

    /**
     * Consumer Group 列表分页每页最大条数。
     */
    private Integer maxConsumerGroupPageSize = 100;

    /**
     * 最近消息查询最大条数。
     */
    private Integer maxRecentMessageCount = 50;

    /**
     * 最近消息单条 value 最大返回长度。
     * 超过时会截断并追加省略提示，避免前端页面渲染压力过大。
     */
    private Integer maxMessageValueLength = 4000;

    /**
     * Lag 查询最小时间间隔（秒）。
     * 过于频繁时会拒绝请求，用于保护 Kafka。
     */
    private Integer lagQueryMinIntervalSeconds = 3;

    /**
     * 最近消息读取时，每次 poll 的超时时间（毫秒）。
     */
    private Integer consumerPollTimeoutMs = 1200;

    /**
     * 最近消息读取时，最多轮询次数。
     */
    private Integer consumerPollMaxRounds = 5;

    /**
     * Kafka AdminClient 请求超时时间（秒）。
     */
    private Integer adminTimeoutSeconds = 8;

    /**
     * 允许访问 Kafka 监控模块的角色列表。
     */
    private List<String> allowedRoles = List.of("ADMIN", "OPS", "DEV");
}
