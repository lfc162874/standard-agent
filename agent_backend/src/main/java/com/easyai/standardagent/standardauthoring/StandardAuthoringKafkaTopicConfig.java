package com.easyai.standardagent.standardauthoring;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * 标准编写模块 Kafka Topic 自动创建配置。
 * 用于在应用启动时尽量保证任务 Topic 可用，避免监听器因 Topic 缺失启动失败。
 */
@Configuration
@RequiredArgsConstructor
public class StandardAuthoringKafkaTopicConfig {

    private final StandardAuthoringProperties standardAuthoringProperties;

    /**
     * 注册标准编写任务 Topic。
     */
    @Bean
    public NewTopic standardAuthoringTaskTopic() {
        StandardAuthoringProperties.Queue queue = standardAuthoringProperties.getQueue();
        int partitions = Math.max(1, queue.getPartitions());
        short replicas = (short) Math.max(1, queue.getReplicas());
        return TopicBuilder.name(queue.getTopic())
            .partitions(partitions)
            .replicas(replicas)
            .build();
    }
}
