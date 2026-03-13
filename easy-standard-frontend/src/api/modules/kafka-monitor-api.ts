import http, { unwrapResponse } from '@/api/http';
import type {
  ApiResponse,
  KafkaClusterOverview,
  KafkaConsumerLagDetail,
  KafkaConsumerGroupPage,
  KafkaConsumerGroupQuery,
  KafkaRecentMessageResponse,
  KafkaMessageQuery,
  KafkaTopicDetail,
  KafkaTopicPage,
  KafkaTopicQuery
} from '@/api/contracts';

const LIST_TIMEOUT = 30000;
const DETAIL_TIMEOUT = 60000;

export const kafkaMonitorApi = {
  getClusterOverview(): Promise<KafkaClusterOverview> {
    return http.get<ApiResponse<KafkaClusterOverview>>('/kafka-monitor/dashboard', { timeout: LIST_TIMEOUT }).then(unwrapResponse);
  },
  listTopics(params: KafkaTopicQuery = {}): Promise<KafkaTopicPage> {
    return http
      .get<ApiResponse<KafkaTopicPage>>('/kafka-monitor/topics', {
        timeout: LIST_TIMEOUT,
        params
      })
      .then(unwrapResponse);
  },
  getTopicDetail(topicName: string): Promise<KafkaTopicDetail> {
    return http
      .get<ApiResponse<KafkaTopicDetail>>(`/kafka-monitor/topics/${encodeURIComponent(topicName)}`, { timeout: DETAIL_TIMEOUT })
      .then(unwrapResponse);
  },
  listConsumerGroups(params: KafkaConsumerGroupQuery = {}): Promise<KafkaConsumerGroupPage> {
    return http
      .get<ApiResponse<KafkaConsumerGroupPage>>('/kafka-monitor/consumer-groups', {
        timeout: LIST_TIMEOUT,
        params
      })
      .then(unwrapResponse);
  },
  getConsumerGroupLags(groupId: string, topic?: string): Promise<KafkaConsumerLagDetail> {
    return http
      .get<ApiResponse<KafkaConsumerLagDetail>>(`/kafka-monitor/consumer-groups/${encodeURIComponent(groupId)}/lags`, {
        timeout: DETAIL_TIMEOUT,
        params: topic ? { topic } : undefined
      })
      .then(unwrapResponse);
  },
  listMessages(params: KafkaMessageQuery): Promise<KafkaRecentMessageResponse> {
    return http
      .get<ApiResponse<KafkaRecentMessageResponse>>('/kafka-monitor/messages', {
        timeout: DETAIL_TIMEOUT,
        params
      })
      .then(unwrapResponse);
  }
};
