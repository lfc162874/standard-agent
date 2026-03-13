package com.easyai.standardagent.service.impl;

import com.easyai.standardagent.common.enums.ErrorCode;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.config.KafkaMonitorProperties;
import com.easyai.standardagent.exception.BusinessException;
import com.easyai.standardagent.service.KafkaMonitorService;
import com.easyai.standardagent.vo.KafkaConsumerGroupItemVo;
import com.easyai.standardagent.vo.KafkaConsumerGroupPageVo;
import com.easyai.standardagent.vo.KafkaConsumerLagItemVo;
import com.easyai.standardagent.vo.KafkaConsumerLagSummaryVo;
import com.easyai.standardagent.vo.KafkaDashboardVo;
import com.easyai.standardagent.vo.KafkaTopicDetailVo;
import com.easyai.standardagent.vo.KafkaTopicItemVo;
import com.easyai.standardagent.vo.KafkaTopicMessagePageVo;
import com.easyai.standardagent.vo.KafkaTopicMessageVo;
import com.easyai.standardagent.vo.KafkaTopicPageVo;
import com.easyai.standardagent.vo.KafkaTopicPartitionVo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.ConsumerGroupDescription;
import org.apache.kafka.clients.admin.ConsumerGroupListing;
import org.apache.kafka.clients.admin.DescribeClusterResult;
import org.apache.kafka.clients.admin.ListOffsetsResult;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.admin.TopicListing;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.Node;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.TopicPartitionInfo;
import org.apache.kafka.common.errors.GroupIdNotFoundException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * Kafka 监控服务实现。
 * 按文档要求提供只读观测能力，包含 Dashboard / Topic / Consumer Group / Lag / 最近消息。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaMonitorServiceImpl implements KafkaMonitorService {

    private static final String ROLE_PREFIX = "ROLE_";

    private final KafkaProperties kafkaProperties;
    private final KafkaMonitorProperties kafkaMonitorProperties;

    /**
     * Lag 查询频率限制状态（key = userId + scope）。
     */
    private final ConcurrentMap<String, Long> lagQueryLastAccessMap = new ConcurrentHashMap<>();

    @Override
    public KafkaDashboardVo dashboard(AuthenticatedUser authenticatedUser) {
        requireMonitorRole(authenticatedUser);

        log.info("【Kafka监控】开始查询Dashboard。operatorUserId={}", authenticatedUser.getUserId());
        try (AdminClient adminClient = createAdminClient()) {
            DescribeClusterResult clusterResult = adminClient.describeCluster();
            Collection<Node> nodes = awaitFuture(clusterResult.nodes(), "查询Broker节点");
            String clusterId = awaitFuture(clusterResult.clusterId(), "查询集群ID");
            Collection<TopicListing> topics = awaitFuture(
                adminClient.listTopics(listTopicOptions()).listings(),
                "查询Topic列表"
            );
            Collection<ConsumerGroupListing> groups = awaitFuture(
                adminClient.listConsumerGroups().all(),
                "查询Consumer Group列表"
            );

            List<String> brokerAddresses = nodes.stream()
                .sorted(Comparator.comparingInt(Node::id))
                .map(node -> node.id() + "@" + node.host() + ":" + node.port())
                .toList();

            return new KafkaDashboardVo(
                clusterId,
                "UP",
                nodes.size(),
                brokerAddresses,
                topics.size(),
                groups.size()
            );
        }
    }

    @Override
    public KafkaTopicPageVo listTopics(AuthenticatedUser authenticatedUser, Integer pageNo, Integer pageSize, String keyword) {
        requireMonitorRole(authenticatedUser);

        int safePageNo = normalizePageNo(pageNo);
        int safePageSize = normalizePageSize(pageSize, kafkaMonitorProperties.getMaxTopicPageSize(), 20);
        String safeKeyword = normalizeKeyword(keyword);
        log.info(
            "【Kafka监控】开始查询Topic列表。operatorUserId={}, pageNo={}, pageSize={}, keyword={}",
            authenticatedUser.getUserId(), safePageNo, safePageSize, safeKeyword
        );

        try (AdminClient adminClient = createAdminClient()) {
            List<TopicListing> filteredTopics = awaitFuture(
                adminClient.listTopics(listTopicOptions()).listings(),
                "查询Topic列表"
            )
                .stream()
                .filter(topic -> containsIgnoreCase(topic.name(), safeKeyword))
                .sorted(Comparator.comparing(TopicListing::name, String.CASE_INSENSITIVE_ORDER))
                .toList();

            long total = filteredTopics.size();
            List<TopicListing> pageTopics = pageSlice(filteredTopics, safePageNo, safePageSize);
            if (pageTopics.isEmpty()) {
                return new KafkaTopicPageVo(safePageNo, safePageSize, total, List.of());
            }

            List<String> topicNames = pageTopics.stream().map(TopicListing::name).toList();
            Map<String, TopicDescription> descriptions = awaitFuture(
                adminClient.describeTopics(topicNames).allTopicNames(),
                "查询Topic详情"
            );

            List<KafkaTopicItemVo> records = pageTopics.stream()
                .map(topicListing -> toTopicItemVo(topicListing, descriptions.get(topicListing.name())))
                .toList();
            return new KafkaTopicPageVo(safePageNo, safePageSize, total, records);
        }
    }

    @Override
    public KafkaTopicDetailVo topicDetail(AuthenticatedUser authenticatedUser, String topicName) {
        requireMonitorRole(authenticatedUser);
        String safeTopicName = normalizeRequired(topicName, "topicName 不能为空");

        log.info("【Kafka监控】开始查询Topic详情。operatorUserId={}, topic={}", authenticatedUser.getUserId(), safeTopicName);
        try (AdminClient adminClient = createAdminClient()) {
            TopicDescription description = describeSingleTopic(adminClient, safeTopicName);
            List<KafkaTopicPartitionVo> partitions = description.partitions().stream()
                .sorted(Comparator.comparingInt(TopicPartitionInfo::partition))
                .map(this::toTopicPartitionVo)
                .toList();

            int replicationFactor = partitions.isEmpty() ? 0 : partitions.get(0).replicaNodeIds().size();
            return new KafkaTopicDetailVo(
                description.name(),
                partitions.size(),
                replicationFactor,
                description.isInternal(),
                partitions
            );
        }
    }

    @Override
    public KafkaConsumerGroupPageVo listConsumerGroups(
        AuthenticatedUser authenticatedUser,
        Integer pageNo,
        Integer pageSize,
        String keyword
    ) {
        requireMonitorRole(authenticatedUser);
        checkLagQueryFrequency(authenticatedUser, "listConsumerGroups");

        int safePageNo = normalizePageNo(pageNo);
        int safePageSize = normalizePageSize(pageSize, kafkaMonitorProperties.getMaxConsumerGroupPageSize(), 20);
        String safeKeyword = normalizeKeyword(keyword);
        log.info(
            "【Kafka监控】开始查询Consumer Group列表。operatorUserId={}, pageNo={}, pageSize={}, keyword={}",
            authenticatedUser.getUserId(), safePageNo, safePageSize, safeKeyword
        );

        try (AdminClient adminClient = createAdminClient()) {
            List<String> allGroupIds = awaitFuture(adminClient.listConsumerGroups().all(), "查询Consumer Group列表")
                .stream()
                .map(ConsumerGroupListing::groupId)
                .filter(groupId -> containsIgnoreCase(groupId, safeKeyword))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();

            long total = allGroupIds.size();
            List<String> pageGroupIds = pageSlice(allGroupIds, safePageNo, safePageSize);
            if (pageGroupIds.isEmpty()) {
                return new KafkaConsumerGroupPageVo(safePageNo, safePageSize, total, List.of());
            }

            Map<String, ConsumerGroupDescription> descriptions = awaitFuture(
                adminClient.describeConsumerGroups(pageGroupIds).all(),
                "查询Consumer Group详情"
            );

            List<KafkaConsumerGroupItemVo> records = new ArrayList<>();
            for (String groupId : pageGroupIds) {
                ConsumerGroupDescription description = descriptions.get(groupId);
                GroupLagSnapshot lagSnapshot = fetchGroupLagSnapshot(adminClient, groupId, null);
                String state = description == null || description.state() == null
                    ? "UNKNOWN"
                    : description.state().name();
                records.add(new KafkaConsumerGroupItemVo(
                    groupId,
                    state,
                    lagSnapshot.topics(),
                    lagSnapshot.records().size(),
                    lagSnapshot.totalLag()
                ));
            }
            return new KafkaConsumerGroupPageVo(safePageNo, safePageSize, total, records);
        }
    }

    @Override
    public KafkaConsumerLagSummaryVo consumerGroupLags(AuthenticatedUser authenticatedUser, String groupId, String topic) {
        requireMonitorRole(authenticatedUser);
        String safeGroupId = normalizeRequired(groupId, "groupId 不能为空");
        String safeTopic = normalizeKeyword(topic);
        checkLagQueryFrequency(authenticatedUser, "groupLag-" + safeGroupId);

        log.info(
            "【Kafka监控】开始查询Consumer Group Lag。operatorUserId={}, groupId={}, topic={}",
            authenticatedUser.getUserId(), safeGroupId, safeTopic
        );

        try (AdminClient adminClient = createAdminClient()) {
            GroupLagSnapshot lagSnapshot = fetchGroupLagSnapshot(adminClient, safeGroupId, safeTopic);
            List<KafkaConsumerLagItemVo> sorted = lagSnapshot.records().stream()
                .sorted(Comparator.comparingLong(KafkaConsumerLagItemVo::lag).reversed()
                    .thenComparing(KafkaConsumerLagItemVo::topic)
                    .thenComparingInt(KafkaConsumerLagItemVo::partition))
                .toList();
            return new KafkaConsumerLagSummaryVo(safeGroupId, lagSnapshot.totalLag(), sorted);
        }
    }

    @Override
    public KafkaTopicMessagePageVo recentMessages(
        AuthenticatedUser authenticatedUser,
        String topic,
        Integer limit,
        Integer partition
    ) {
        requireMonitorRole(authenticatedUser);
        String safeTopic = normalizeRequired(topic, "topic 不能为空");
        int safeLimit = normalizePositive(limit, 20);
        int maxRecentMessageCount = normalizePositive(kafkaMonitorProperties.getMaxRecentMessageCount(), 50);
        if (safeLimit > maxRecentMessageCount) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "limit 超出上限，最大允许 " + maxRecentMessageCount);
        }
        if (partition != null && partition < 0) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "partition 最小为 0");
        }

        log.info(
            "【Kafka监控】开始查询最近消息。operatorUserId={}, topic={}, limit={}, partition={}",
            authenticatedUser.getUserId(), safeTopic, safeLimit, partition
        );

        TopicDescription topicDescription;
        try (AdminClient adminClient = createAdminClient()) {
            topicDescription = describeSingleTopic(adminClient, safeTopic);
        }

        List<Integer> targetPartitions = resolveTargetPartitions(topicDescription, partition);
        List<TopicPartition> topicPartitions = targetPartitions.stream()
            .map(partitionNo -> new TopicPartition(safeTopic, partitionNo))
            .toList();

        List<KafkaTopicMessageVo> records = readRecentMessages(topicPartitions, safeLimit);
        return new KafkaTopicMessagePageVo(
            safeTopic,
            partition,
            safeLimit,
            records.size(),
            records
        );
    }

    private List<KafkaTopicMessageVo> readRecentMessages(List<TopicPartition> topicPartitions, int limit) {
        if (topicPartitions.isEmpty()) {
            return List.of();
        }
        int pollTimeoutMs = normalizePositive(kafkaMonitorProperties.getConsumerPollTimeoutMs(), 1200);
        int maxPollRounds = normalizePositive(kafkaMonitorProperties.getConsumerPollMaxRounds(), 5);

        Map<String, Object> consumerProps = new HashMap<>(kafkaProperties.buildConsumerProperties());
        consumerProps.put(ConsumerConfig.GROUP_ID_CONFIG, "kafka-monitor-view-" + UUID.randomUUID());
        consumerProps.put(ConsumerConfig.CLIENT_ID_CONFIG, "kafka-monitor-viewer-" + System.currentTimeMillis());
        consumerProps.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false);
        consumerProps.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "latest");

        try (Consumer<String, String> consumer = new KafkaConsumer<>(consumerProps)) {
            consumer.assign(topicPartitions);
            // 先触发一次 poll，确保分配生效后可安全读取 offset。
            consumer.poll(Duration.ZERO);

            Map<TopicPartition, Long> beginningOffsets = consumer.beginningOffsets(topicPartitions);
            Map<TopicPartition, Long> endOffsets = consumer.endOffsets(topicPartitions);
            for (TopicPartition topicPartition : topicPartitions) {
                long begin = beginningOffsets.getOrDefault(topicPartition, 0L);
                long end = endOffsets.getOrDefault(topicPartition, 0L);
                long start = Math.max(begin, end - limit);
                consumer.seek(topicPartition, start);
            }

            List<ConsumerRecord<String, String>> allRecords = new ArrayList<>();
            for (int round = 0; round < maxPollRounds; round++) {
                ConsumerRecords<String, String> polled = consumer.poll(Duration.ofMillis(pollTimeoutMs));
                if (polled.isEmpty()) {
                    continue;
                }
                polled.forEach(allRecords::add);

                boolean reachEnd = topicPartitions.stream().allMatch(partition -> {
                    long end = endOffsets.getOrDefault(partition, 0L);
                    return consumer.position(partition) >= end;
                });
                if (reachEnd) {
                    break;
                }
            }

            return allRecords.stream()
                .sorted(
                    Comparator.comparingLong(ConsumerRecord<String, String>::timestamp).reversed()
                        .thenComparing(Comparator.comparingLong(ConsumerRecord<String, String>::offset).reversed())
                )
                .limit(limit)
                .map(this::toTopicMessageVo)
                .toList();
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("读取Topic最近消息失败。partitions={}", topicPartitions, ex);
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "读取最近消息失败: " + simplifyCauseMessage(ex));
        }
    }

    private TopicDescription describeSingleTopic(AdminClient adminClient, String topicName) {
        try {
            Map<String, TopicDescription> result = awaitFuture(
                adminClient.describeTopics(List.of(topicName)).allTopicNames(),
                "查询Topic详情"
            );
            TopicDescription description = result.get(topicName);
            if (description == null) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "Topic 不存在: " + topicName);
            }
            return description;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "查询Topic详情失败: " + simplifyCauseMessage(ex));
        }
    }

    private GroupLagSnapshot fetchGroupLagSnapshot(AdminClient adminClient, String groupId, String topicFilter) {
        try {
            Map<TopicPartition, OffsetAndMetadata> committedOffsets = awaitFuture(
                adminClient.listConsumerGroupOffsets(groupId).partitionsToOffsetAndMetadata(),
                "查询消费组位点"
            );
            if (committedOffsets == null || committedOffsets.isEmpty()) {
                return new GroupLagSnapshot(0L, List.of(), List.of());
            }

            Map<TopicPartition, OffsetAndMetadata> filteredOffsets = committedOffsets.entrySet().stream()
                .filter(entry -> entry.getValue() != null)
                .filter(entry -> !StringUtils.hasText(topicFilter) || topicFilter.equals(entry.getKey().topic()))
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
            if (filteredOffsets.isEmpty()) {
                return new GroupLagSnapshot(0L, List.of(), List.of());
            }

            Map<TopicPartition, OffsetSpec> latestOffsetQuery = new LinkedHashMap<>();
            filteredOffsets.keySet().forEach(topicPartition -> latestOffsetQuery.put(topicPartition, OffsetSpec.latest()));
            Map<TopicPartition, ListOffsetsResult.ListOffsetsResultInfo> latestOffsetMap = awaitFuture(
                adminClient.listOffsets(latestOffsetQuery).all(),
                "查询分区最新位点"
            );

            long totalLag = 0L;
            List<KafkaConsumerLagItemVo> lagItems = new ArrayList<>();
            for (Map.Entry<TopicPartition, OffsetAndMetadata> entry : filteredOffsets.entrySet()) {
                TopicPartition topicPartition = entry.getKey();
                long consumerOffset = Math.max(entry.getValue().offset(), 0L);
                long latestOffset = 0L;
                if (latestOffsetMap != null && latestOffsetMap.get(topicPartition) != null) {
                    latestOffset = Math.max(latestOffsetMap.get(topicPartition).offset(), 0L);
                }
                long lag = Math.max(latestOffset - consumerOffset, 0L);
                totalLag += lag;
                lagItems.add(new KafkaConsumerLagItemVo(
                    topicPartition.topic(),
                    topicPartition.partition(),
                    consumerOffset,
                    latestOffset,
                    lag
                ));
            }
            List<String> topics = lagItems.stream()
                .map(KafkaConsumerLagItemVo::topic)
                .distinct()
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
            return new GroupLagSnapshot(totalLag, lagItems, topics);
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            Throwable rootCause = unwrapExecutionCause(ex);
            if (rootCause instanceof GroupIdNotFoundException) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "Consumer Group 不存在: " + groupId);
            }
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "查询Consumer Group Lag失败: " + simplifyCauseMessage(ex));
        }
    }

    private KafkaTopicItemVo toTopicItemVo(TopicListing topicListing, TopicDescription description) {
        if (description == null) {
            return new KafkaTopicItemVo(topicListing.name(), 0, 0, topicListing.isInternal());
        }
        int partitionCount = description.partitions().size();
        int replicationFactor = partitionCount == 0 ? 0 : description.partitions().get(0).replicas().size();
        return new KafkaTopicItemVo(topicListing.name(), partitionCount, replicationFactor, topicListing.isInternal());
    }

    private KafkaTopicPartitionVo toTopicPartitionVo(TopicPartitionInfo partitionInfo) {
        Node leader = partitionInfo.leader();
        Integer leaderId = leader == null ? null : leader.id();
        String leaderHost = leader == null ? null : leader.host();
        Integer leaderPort = leader == null ? null : leader.port();

        List<Integer> replicaNodeIds = partitionInfo.replicas().stream()
            .map(Node::id)
            .toList();
        List<Integer> isrNodeIds = partitionInfo.isr().stream()
            .map(Node::id)
            .toList();

        return new KafkaTopicPartitionVo(
            partitionInfo.partition(),
            leaderId,
            leaderHost,
            leaderPort,
            replicaNodeIds,
            isrNodeIds
        );
    }

    private KafkaTopicMessageVo toTopicMessageVo(ConsumerRecord<String, String> record) {
        LocalDateTime timestamp = null;
        if (record.timestamp() > 0) {
            timestamp = LocalDateTime.ofInstant(Instant.ofEpochMilli(record.timestamp()), ZoneId.systemDefault());
        }
        return new KafkaTopicMessageVo(
            record.offset(),
            record.partition(),
            record.key(),
            clipMessageValue(record.value()),
            timestamp
        );
    }

    private List<Integer> resolveTargetPartitions(TopicDescription topicDescription, Integer partition) {
        List<Integer> allPartitions = topicDescription.partitions().stream()
            .map(TopicPartitionInfo::partition)
            .sorted()
            .toList();
        if (partition == null) {
            return allPartitions;
        }
        if (!allPartitions.contains(partition)) {
            throw new BusinessException(
                ErrorCode.BAD_REQUEST,
                "partition 不存在，topic=" + topicDescription.name() + ", partition=" + partition
            );
        }
        return List.of(partition);
    }

    private AdminClient createAdminClient() {
        Map<String, Object> adminProperties = new HashMap<>(kafkaProperties.buildConsumerProperties());
        adminProperties.putAll(kafkaProperties.getProperties());
        if (adminProperties.get(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG) == null) {
            adminProperties.put(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, kafkaProperties.getBootstrapServers());
        }
        // AdminClient 不需要消费者组参数，避免误用已有业务 consumer group。
        adminProperties.remove(ConsumerConfig.GROUP_ID_CONFIG);
        adminProperties.remove(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG);
        adminProperties.remove(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG);
        int timeoutMs = Math.max(1000, normalizePositive(kafkaMonitorProperties.getAdminTimeoutSeconds(), 8) * 1000);
        adminProperties.putIfAbsent(AdminClientConfig.REQUEST_TIMEOUT_MS_CONFIG, timeoutMs);
        adminProperties.putIfAbsent(AdminClientConfig.DEFAULT_API_TIMEOUT_MS_CONFIG, timeoutMs);
        return AdminClient.create(adminProperties);
    }

    private org.apache.kafka.clients.admin.ListTopicsOptions listTopicOptions() {
        return new org.apache.kafka.clients.admin.ListTopicsOptions().listInternal(true);
    }

    private <T> T awaitFuture(KafkaFuture<T> future, String action) {
        try {
            int timeoutSeconds = normalizePositive(kafkaMonitorProperties.getAdminTimeoutSeconds(), 8);
            return future.get(timeoutSeconds, TimeUnit.SECONDS);
        } catch (TimeoutException ex) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Kafka 监控查询超时: " + action);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            if (cause instanceof UnknownTopicOrPartitionException) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "Topic 不存在");
            }
            if (cause instanceof GroupIdNotFoundException) {
                throw new BusinessException(ErrorCode.BAD_REQUEST, "Consumer Group 不存在");
            }
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Kafka 监控查询失败(" + action + "): " + simplifyCauseMessage(cause));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "Kafka 监控查询被中断");
        }
    }

    private Throwable unwrapExecutionCause(Throwable throwable) {
        if (throwable instanceof ExecutionException executionException && executionException.getCause() != null) {
            return executionException.getCause();
        }
        return throwable;
    }

    private String simplifyCauseMessage(Throwable throwable) {
        Throwable root = throwable == null ? null : unwrapExecutionCause(throwable);
        if (root == null || !StringUtils.hasText(root.getMessage())) {
            return "未知错误";
        }
        return root.getMessage();
    }

    private void requireMonitorRole(AuthenticatedUser authenticatedUser) {
        if (authenticatedUser == null || authenticatedUser.getUserId() == null) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        String roleCode = normalizeRequired(authenticatedUser.getRoleCode(), "用户角色缺失");
        String normalizedRoleCode = roleCode.toUpperCase(Locale.ROOT);
        if (normalizedRoleCode.startsWith(ROLE_PREFIX)) {
            normalizedRoleCode = normalizedRoleCode.substring(ROLE_PREFIX.length());
        }

        Set<String> allowRoles = kafkaMonitorProperties.getAllowedRoles() == null
            ? Set.of("ADMIN", "OPS", "DEV")
            : kafkaMonitorProperties.getAllowedRoles().stream()
                .filter(StringUtils::hasText)
                .map(value -> value.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (!allowRoles.contains(normalizedRoleCode)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "仅管理员/运维/开发角色可访问 Kafka 监控模块");
        }
    }

    private void checkLagQueryFrequency(AuthenticatedUser authenticatedUser, String scope) {
        Integer configuredValue = kafkaMonitorProperties.getLagQueryMinIntervalSeconds();
        int minIntervalSeconds = configuredValue == null ? 3 : Math.max(0, configuredValue);
        if (minIntervalSeconds <= 0) {
            return;
        }

        String key = authenticatedUser.getUserId() + ":" + scope;
        long now = System.currentTimeMillis();
        long minIntervalMs = minIntervalSeconds * 1000L;

        Long lastAccessTime = lagQueryLastAccessMap.put(key, now);
        if (lastAccessTime == null) {
            return;
        }
        long elapsed = now - lastAccessTime;
        if (elapsed >= minIntervalMs) {
            return;
        }

        // 回滚本次写入，避免频繁失败请求持续覆盖上一时间戳。
        lagQueryLastAccessMap.put(key, lastAccessTime);
        long waitSeconds = Math.max(1L, (minIntervalMs - elapsed + 999L) / 1000L);
        throw new BusinessException(ErrorCode.BUSINESS_ERROR, "Lag 查询过于频繁，请 " + waitSeconds + " 秒后重试");
    }

    private String clipMessageValue(String value) {
        if (value == null) {
            return null;
        }
        int maxLength = normalizePositive(kafkaMonitorProperties.getMaxMessageValueLength(), 4000);
        if (value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength) + "...(内容已截断)";
    }

    private String normalizeKeyword(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private String normalizeRequired(String value, String errorMessage) {
        if (!StringUtils.hasText(value)) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, errorMessage);
        }
        return value.trim();
    }

    private boolean containsIgnoreCase(String source, String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return true;
        }
        if (!StringUtils.hasText(source)) {
            return false;
        }
        return source.toLowerCase(Locale.ROOT).contains(keyword.toLowerCase(Locale.ROOT));
    }

    private int normalizePageNo(Integer pageNo) {
        return normalizePositive(pageNo, 1);
    }

    private int normalizePageSize(Integer pageSize, Integer maxPageSize, int defaultPageSize) {
        int safePageSize = normalizePositive(pageSize, defaultPageSize);
        int safeMaxPageSize = normalizePositive(maxPageSize, 100);
        return Math.min(safePageSize, safeMaxPageSize);
    }

    private int normalizePositive(Integer value, int defaultValue) {
        if (value == null || value <= 0) {
            return defaultValue;
        }
        return value;
    }

    private <T> List<T> pageSlice(List<T> source, int pageNo, int pageSize) {
        if (source == null || source.isEmpty()) {
            return List.of();
        }
        int fromIndex = (pageNo - 1) * pageSize;
        if (fromIndex >= source.size()) {
            return List.of();
        }
        int toIndex = Math.min(fromIndex + pageSize, source.size());
        return source.subList(fromIndex, toIndex);
    }

    private record GroupLagSnapshot(long totalLag, List<KafkaConsumerLagItemVo> records, List<String> topics) {
    }
}
