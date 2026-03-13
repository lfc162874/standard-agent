package com.easyai.standardagent.fileparse;

import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * 文件解析模块 Kafka Topic 自动创建配置。
 * 用于在应用启动时尽量保证 file_parse_topic 存在，避免监听器因缺失 Topic 启动失败。
 */
@Configuration
@RequiredArgsConstructor
public class FileParseKafkaTopicConfig {

    private final FileParseProperties fileParseProperties;

    /**
     * 注册文件解析任务 Topic。
     */
    @Bean
    public NewTopic fileParseTaskTopic() {
        FileParseProperties.Queue queue = fileParseProperties.getQueue();
        int partitions = Math.max(1, queue.getPartitions());
        short replicas = (short) Math.max(1, queue.getReplicas());
        return TopicBuilder.name(queue.getTopic())
            .partitions(partitions)
            .replicas(replicas)
            .build();
    }
}
