package com.easyai.standardagent.vector;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.ConsumerGroupDescription;
import org.apache.kafka.clients.admin.MemberDescription;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.common.TopicPartitionInfo;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * 向量任务队列 Topic 启动校验器。
 * 在应用启动阶段输出“Kafka地址 + Topic分区信息”，帮助快速定位无分区分配问题。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VectorQueueTopicVerifier implements ApplicationRunner {

    private final KafkaProperties kafkaProperties;
    private final VectorProperties vectorProperties;

    @Override
    public void run(ApplicationArguments args) throws Exception {
        String topic = vectorProperties.getQueue().getTopic();
        String groupId = vectorProperties.getQueue().getGroupId();

        Map<String, Object> adminProps = new HashMap<>(kafkaProperties.buildConsumerProperties());
        adminProps.putAll(kafkaProperties.getProperties());
        adminProps.putIfAbsent(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaProperties.getBootstrapServers());
        adminProps.putIfAbsent(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, 8000);
        adminProps.putIfAbsent(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, 8000);

        try (AdminClient adminClient = AdminClient.create(adminProps)) {
            TopicDescription topicDescription = adminClient
                .describeTopics(java.util.List.of(topic))
                .allTopicNames()
                .get(8, TimeUnit.SECONDS)
                .get(topic);
            int partitionCount = topicDescription == null ? 0 : topicDescription.partitions().size();
            log.info(
                "【向量队列校验】bootstrapServers={}, topic={}, groupId={}, partitionCount={}, 含义=用于确认生产与消费是否连接同一Kafka并订阅到有效分区",
                kafkaProperties.getBootstrapServers(), topic, groupId, partitionCount
            );
            logConsumerOffsetsTopicHealth(adminClient);
        } catch (Exception ex) {
            log.error(
                "【向量队列校验失败】bootstrapServers={}, topic={}, groupId={}, 含义=Topic不可见或Kafka不可达，将导致消费者无法分配分区",
                kafkaProperties.getBootstrapServers(), topic, groupId, ex
            );
            throw ex;
        }

        // 延迟检查一次消费组成员分配，判断分区是否被其他实例占用。
        CompletableFuture.runAsync(() -> logGroupAssignment(adminProps, topic, groupId),
            CompletableFuture.delayedExecutor(10, TimeUnit.SECONDS));
    }

    private void logConsumerOffsetsTopicHealth(AdminClient adminClient) {
        final String offsetsTopic = "__consumer_offsets";
        try {
            TopicDescription offsetsDescription = adminClient
                .describeTopics(List.of(offsetsTopic))
                .allTopicNames()
                .get(8, TimeUnit.SECONDS)
                .get(offsetsTopic);
            if (offsetsDescription == null) {
                log.warn("【Kafka内部主题校验】topic={} 未返回描述信息，消费组协调可能异常", offsetsTopic);
                return;
            }

            int partitionCount = offsetsDescription.partitions().size();
            long unavailableLeaderCount = offsetsDescription.partitions().stream()
                .map(TopicPartitionInfo::leader)
                .filter(leader -> leader == null || leader.id() < 0)
                .count();
            log.info(
                "【Kafka内部主题校验】topic={}, partitionCount={}, unavailableLeaderCount={}, 含义=若unavailableLeaderCount>0会导致消费组协调/分区分配异常",
                offsetsTopic,
                partitionCount,
                unavailableLeaderCount
            );
        } catch (Exception ex) {
            log.warn("【Kafka内部主题校验失败】topic={}, reasonType={}, reason={}",
                offsetsTopic, unwrapRootCause(ex).getClass().getName(), unwrapRootCause(ex).getMessage());
        }
    }

    private void logGroupAssignment(Map<String, Object> adminProps, String topic, String groupId) {
        Exception lastException = null;
        for (int attempt = 1; attempt <= 3; attempt++) {
            try (AdminClient adminClient = AdminClient.create(adminProps)) {
                Map<String, ConsumerGroupDescription> descriptionMap = adminClient
                    .describeConsumerGroups(List.of(groupId))
                    .all()
                    .get(8, TimeUnit.SECONDS);
                ConsumerGroupDescription description = descriptionMap.get(groupId);
                if (description == null) {
                    log.warn("【消费组分配校验】groupId={} 未找到描述信息，topic={}, attempt={}", groupId, topic, attempt);
                    return;
                }

                List<String> memberAssignment = description.members().stream()
                    .map(this::formatMemberAssignment)
                    .toList();
                log.info(
                    "【消费组分配校验】groupId={}, state={}, memberCount={}, members={}, 含义=用于判断分区是否被其他实例占用",
                    groupId,
                    description.state(),
                    description.members().size(),
                    memberAssignment
                );
                return;
            } catch (Exception ex) {
                lastException = ex;
                Throwable root = unwrapRootCause(ex);
                log.warn(
                    "【消费组分配校验失败】groupId={}, topic={}, attempt={}, reasonType={}, reason={}",
                    groupId,
                    topic,
                    attempt,
                    root.getClass().getName(),
                    root.getMessage()
                );
                if (attempt < 3) {
                    try {
                        TimeUnit.SECONDS.sleep(5);
                    } catch (InterruptedException interruptedException) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                }
            }
        }
        if (lastException != null) {
            log.warn("【消费组分配校验最终失败】groupId={}, topic={}, 含义=请根据堆栈定位Kafka消费组元数据异常", groupId, topic,
                lastException);
        }
    }

    private Throwable unwrapRootCause(Throwable ex) {
        if (ex instanceof ExecutionException executionException && executionException.getCause() != null) {
            return executionException.getCause();
        }
        return ex;
    }

    private String formatMemberAssignment(MemberDescription member) {
        var partitions = member.assignment().topicPartitions();
        return "clientId=" + member.clientId()
            + ",host=" + member.host()
            + ",partitions=" + partitions;
    }
}
