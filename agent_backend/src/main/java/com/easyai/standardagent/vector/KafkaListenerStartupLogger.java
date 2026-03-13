package com.easyai.standardagent.vector;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

/**
 * Kafka 监听器启动状态日志。
 * 用于快速确认监听器是否已注册并处于运行状态。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KafkaListenerStartupLogger implements ApplicationRunner {

    private final KafkaListenerEndpointRegistry kafkaListenerEndpointRegistry;

    @Override
    public void run(ApplicationArguments args) {
        Collection<MessageListenerContainer> containers = kafkaListenerEndpointRegistry.getListenerContainers();
        if (containers.isEmpty()) {
            log.warn("【Kafka监听器状态】当前未发现任何Kafka Listener容器，请检查@EnableKafka与@KafkaListener配置");
            return;
        }

        for (MessageListenerContainer container : containers) {
            var containerProps = container.getContainerProperties();
            log.info(
                "【Kafka监听器状态】id={}, running={}, groupId={}, topics={}, topicPattern={}, 含义=用于确认消费端是否成功启动",
                container.getListenerId(),
                container.isRunning(),
                containerProps.getGroupId(),
                containerProps.getTopics(),
                containerProps.getTopicPattern()
            );
        }

        // 延迟输出一次分区分配结果，帮助判断“线程在poll但无记录”是否由未分配分区导致。
        CompletableFuture.runAsync(
            () -> containers.forEach(container -> log.info(
                "【Kafka分区分配】id={}, assignedPartitions={}, assignmentsByClientId={}, 含义=若为空通常表示当前实例未拿到分区或Topic无可消费数据",
                container.getListenerId(),
                container.getAssignedPartitions(),
                container.getAssignmentsByClientId()
            )),
            CompletableFuture.delayedExecutor(8, TimeUnit.SECONDS)
        );
    }
}
