package com.easyai.standardagent.controller;

import com.easyai.standardagent.common.constants.ApiPathConstants;
import com.easyai.standardagent.common.response.ApiResponse;
import com.easyai.standardagent.common.response.ApiResponses;
import com.easyai.standardagent.config.AuthenticatedUser;
import com.easyai.standardagent.service.KafkaMonitorService;
import com.easyai.standardagent.vo.KafkaConsumerGroupPageVo;
import com.easyai.standardagent.vo.KafkaConsumerLagSummaryVo;
import com.easyai.standardagent.vo.KafkaDashboardVo;
import com.easyai.standardagent.vo.KafkaTopicDetailVo;
import com.easyai.standardagent.vo.KafkaTopicMessagePageVo;
import com.easyai.standardagent.vo.KafkaTopicPageVo;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Kafka 监控接口。
 * 仅提供只读查询能力，统一前缀：/agent-backend/kafka-monitor。
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping(ApiPathConstants.API_PREFIX + "/kafka-monitor")
public class KafkaMonitorController {

    private final KafkaMonitorService kafkaMonitorService;

    /**
     * Kafka Dashboard 概览。
     */
    @GetMapping("/dashboard")
    public ApiResponse<KafkaDashboardVo> dashboard(@AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
        return ApiResponses.success(kafkaMonitorService.dashboard(authenticatedUser));
    }

    /**
     * Topic 列表分页。
     */
    @GetMapping("/topics")
    public ApiResponse<KafkaTopicPageVo> listTopics(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @RequestParam(value = "pageNo", defaultValue = "1") @Min(value = 1, message = "pageNo 最小为 1") Integer pageNo,
        @RequestParam(value = "pageSize", defaultValue = "20") @Min(value = 1, message = "pageSize 最小为 1")
        @Max(value = 500, message = "pageSize 最大为 500") Integer pageSize,
        @RequestParam(value = "keyword", required = false) String keyword
    ) {
        return ApiResponses.success(kafkaMonitorService.listTopics(authenticatedUser, pageNo, pageSize, keyword));
    }

    /**
     * Topic 详情。
     */
    @GetMapping("/topics/{topicName}")
    public ApiResponse<KafkaTopicDetailVo> topicDetail(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("topicName") @NotBlank(message = "topicName 不能为空") String topicName
    ) {
        return ApiResponses.success(kafkaMonitorService.topicDetail(authenticatedUser, topicName));
    }

    /**
     * Consumer Group 列表分页。
     */
    @GetMapping("/consumer-groups")
    public ApiResponse<KafkaConsumerGroupPageVo> listConsumerGroups(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @RequestParam(value = "pageNo", defaultValue = "1") @Min(value = 1, message = "pageNo 最小为 1") Integer pageNo,
        @RequestParam(value = "pageSize", defaultValue = "20") @Min(value = 1, message = "pageSize 最小为 1")
        @Max(value = 500, message = "pageSize 最大为 500") Integer pageSize,
        @RequestParam(value = "keyword", required = false) String keyword
    ) {
        return ApiResponses.success(kafkaMonitorService.listConsumerGroups(authenticatedUser, pageNo, pageSize, keyword));
    }

    /**
     * 查询指定 Consumer Group 的 Lag 明细。
     */
    @GetMapping("/consumer-groups/{groupId}/lags")
    public ApiResponse<KafkaConsumerLagSummaryVo> consumerGroupLags(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @PathVariable("groupId") @NotBlank(message = "groupId 不能为空") String groupId,
        @RequestParam(value = "topic", required = false) String topic
    ) {
        return ApiResponses.success(kafkaMonitorService.consumerGroupLags(authenticatedUser, groupId, topic));
    }

    /**
     * 查询 Topic 最近消息。
     */
    @GetMapping("/messages")
    public ApiResponse<KafkaTopicMessagePageVo> recentMessages(
        @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
        @RequestParam("topic") @NotBlank(message = "topic 不能为空") String topic,
        @RequestParam(value = "limit", defaultValue = "20") @Min(value = 1, message = "limit 最小为 1")
        @Max(value = 200, message = "limit 最大为 200") Integer limit,
        @RequestParam(value = "partition", required = false) @Min(value = 0, message = "partition 最小为 0") Integer partition
    ) {
        return ApiResponses.success(kafkaMonitorService.recentMessages(authenticatedUser, topic, limit, partition));
    }
}
