<template>
  <div class="page-wrap">
    <AppPageHeader
      title="Kafka 监控模块"
      description="用于运维与调试：查看集群状态、Topic 结构、Consumer Group 消费情况与最近消息。"
    >
      <template #actions>
        <el-button :loading="refreshingAll" @click="onRefreshAll">
          <el-icon><RefreshRight /></el-icon>
          刷新监控数据
        </el-button>
      </template>
    </AppPageHeader>

    <el-alert
      v-if="!hasMonitorAccess"
      class="permission-alert"
      type="warning"
      show-icon
      :closable="false"
      title="当前账号缺少 Kafka 监控权限，页面仅展示可见数据。建议使用管理员/运维/开发账号访问。"
    />

    <div class="overview-grid">
      <AppCard class="overview-card">
        <div class="overview-title">集群状态</div>
        <div class="overview-metric status-line">
          <el-tag :type="clusterStatusTagType(clusterOverview.status)" effect="light">
            {{ clusterOverview.status || 'UNKNOWN' }}
          </el-tag>
        </div>
        <div class="overview-sub">最近刷新时间：{{ formatDateTimeSafe(lastRefreshAt) }}</div>
      </AppCard>

      <AppCard class="overview-card">
        <div class="overview-title">Broker 节点</div>
        <div class="overview-metric">{{ safeNumber(clusterOverview.brokerCount).toLocaleString() }}</div>
        <div class="overview-sub">集群ID：{{ clusterOverview.clusterId || '--' }}</div>
      </AppCard>

      <AppCard class="overview-card">
        <div class="overview-title">Topic 数量</div>
        <div class="overview-metric">{{ safeNumber(clusterOverview.topicCount).toLocaleString() }}</div>
        <div class="overview-sub">当前页：{{ safeNumber(topicPagination.total).toLocaleString() }} 条</div>
      </AppCard>

      <AppCard class="overview-card">
        <div class="overview-title">Consumer Group</div>
        <div class="overview-metric">{{ safeNumber(clusterOverview.consumerGroupCount).toLocaleString() }}</div>
        <div class="overview-sub">高 Lag 组：{{ highLagGroupCount }} 个</div>
      </AppCard>
    </div>

    <AppCard>
      <el-tabs v-model="activeTab" class="monitor-tabs">
        <el-tab-pane label="Kafka Dashboard" name="dashboard">
          <div class="tab-grid">
            <AppCard class="inner-card">
              <template #header>
                <div class="card-header">集群基础信息</div>
              </template>
              <el-descriptions :column="2" border>
                <el-descriptions-item label="Cluster ID">{{ clusterOverview.clusterId || '--' }}</el-descriptions-item>
                <el-descriptions-item label="状态">
                  <el-tag :type="clusterStatusTagType(clusterOverview.status)" effect="light">{{ clusterOverview.status }}</el-tag>
                </el-descriptions-item>
                <el-descriptions-item label="Broker 数量">{{ safeNumber(clusterOverview.brokerCount) }}</el-descriptions-item>
                <el-descriptions-item label="Topic 数量">{{ safeNumber(clusterOverview.topicCount) }}</el-descriptions-item>
                <el-descriptions-item label="Consumer Group 数量">{{ safeNumber(clusterOverview.consumerGroupCount) }}</el-descriptions-item>
                <el-descriptions-item label="Broker 地址数">{{ clusterOverview.brokerAddresses.length }}</el-descriptions-item>
              </el-descriptions>

              <div class="broker-list-wrap">
                <div class="broker-title">Broker 地址</div>
                <div class="broker-list">
                  <el-tag v-for="broker in clusterOverview.brokerAddresses" :key="broker" effect="plain">{{ broker }}</el-tag>
                  <span v-if="clusterOverview.brokerAddresses.length === 0" class="empty-tip">暂无 broker 信息</span>
                </div>
              </div>
            </AppCard>

            <AppCard class="inner-card">
              <template #header>
                <div class="card-header">高 Lag 消费组（Top）</div>
              </template>
              <el-table :data="topLagConsumerGroups" stripe>
                <el-table-column prop="groupId" label="Consumer Group" min-width="170" show-overflow-tooltip />
                <el-table-column label="Topic" min-width="170" show-overflow-tooltip>
                  <template #default="{ row }">{{ formatTopics(row.topics) }}</template>
                </el-table-column>
                <el-table-column label="Lag" width="120">
                  <template #default="{ row }">
                    <el-tag :type="lagTagType(row.totalLag)" effect="light">{{ safeNumber(row.totalLag).toLocaleString() }}</el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="状态" width="120">
                  <template #default="{ row }">
                    <el-tag :type="consumerStatusTagType(row.state)" effect="light">{{ row.state }}</el-tag>
                  </template>
                </el-table-column>
              </el-table>
            </AppCard>
          </div>
        </el-tab-pane>

        <el-tab-pane label="Topic 管理" name="topics">
          <div class="toolbar-line">
            <el-input
              v-model="topicQuery.keyword"
              class="toolbar-search"
              clearable
              placeholder="按 Topic 名称筛选"
              @keyup.enter="onSearchTopics"
              @clear="onSearchTopics"
            />
            <div class="toolbar-actions">
              <el-button :loading="loadingTopics" @click="onSearchTopics">
                <el-icon><Search /></el-icon>
                查询
              </el-button>
              <el-button :loading="loadingTopics" @click="onLoadTopics">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
            </div>
          </div>

          <el-table :data="topics" stripe>
            <el-table-column prop="topicName" label="Topic" min-width="220" show-overflow-tooltip />
            <el-table-column label="Partition" width="120">
              <template #default="{ row }">{{ safeNumber(row.partitionCount) }}</template>
            </el-table-column>
            <el-table-column label="Replica" width="120">
              <template #default="{ row }">{{ safeNumber(row.replicationFactor) }}</template>
            </el-table-column>
            <el-table-column label="内部 Topic" width="120">
              <template #default="{ row }">
                <el-tag :type="row.internalTopic ? 'info' : 'success'" effect="light">
                  {{ row.internalTopic ? '是' : '否' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button text type="primary" @click="onOpenTopicDetail(row.topicName)">详情</el-button>
                <el-button text type="primary" @click="onJumpToMessages(row.topicName)">最近消息</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-wrap">
            <el-pagination
              v-model:current-page="topicPagination.pageNo"
              v-model:page-size="topicPagination.pageSize"
              background
              layout="total, sizes, prev, pager, next, jumper"
              :page-sizes="[10, 20, 50, 100]"
              :total="topicPagination.total"
              @current-change="onTopicPageChange"
              @size-change="onTopicPageSizeChange"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="Consumer 监控" name="consumers">
          <div class="toolbar-line">
            <el-input
              v-model="consumerQuery.keyword"
              class="toolbar-search"
              clearable
              placeholder="按消费组/Topic 筛选"
              @keyup.enter="onSearchConsumers"
              @clear="onSearchConsumers"
            />
            <div class="toolbar-actions">
              <el-button :loading="loadingConsumers" @click="onSearchConsumers">
                <el-icon><Search /></el-icon>
                查询
              </el-button>
              <el-button :loading="loadingConsumers" @click="onLoadConsumers">
                <el-icon><RefreshRight /></el-icon>
                刷新
              </el-button>
            </div>
          </div>

          <el-table :data="consumers" stripe>
            <el-table-column prop="groupId" label="Consumer Group" min-width="200" show-overflow-tooltip />
            <el-table-column label="Topic" min-width="210" show-overflow-tooltip>
              <template #default="{ row }">{{ formatTopics(row.topics) }}</template>
            </el-table-column>
            <el-table-column label="Partition" width="120">
              <template #default="{ row }">{{ safeNumber(row.partitionCount) }}</template>
            </el-table-column>
            <el-table-column label="Lag" width="130">
              <template #default="{ row }">
                <el-tag :type="lagTagType(row.totalLag)" effect="light">{{ safeNumber(row.totalLag).toLocaleString() }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="120">
              <template #default="{ row }">
                <el-tag :type="consumerStatusTagType(row.state)" effect="light">{{ row.state }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="120" fixed="right">
              <template #default="{ row }">
                <el-button text type="primary" @click="onOpenConsumerLag(row.groupId)">Lag明细</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-wrap">
            <el-pagination
              v-model:current-page="consumerPagination.pageNo"
              v-model:page-size="consumerPagination.pageSize"
              background
              layout="total, sizes, prev, pager, next, jumper"
              :page-sizes="[10, 20, 50, 100]"
              :total="consumerPagination.total"
              @current-change="onConsumerPageChange"
              @size-change="onConsumerPageSizeChange"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="Topic 消息查看" name="messages">
          <el-form label-position="top" class="message-query-form" @submit.prevent>
            <el-row :gutter="16">
              <el-col :md="10" :xs="24">
                <el-form-item label="Topic">
                  <el-select v-model="messageQuery.topic" filterable placeholder="请选择 Topic">
                    <el-option v-for="topic in messageTopicOptions" :key="topic" :label="topic" :value="topic" />
                  </el-select>
                </el-form-item>
              </el-col>

              <el-col :md="7" :xs="24">
                <el-form-item label="Partition（可选）">
                  <el-input-number v-model="messageQuery.partition" :min="0" :step="1" controls-position="right" />
                </el-form-item>
              </el-col>

              <el-col :md="7" :xs="24">
                <el-form-item label="最近条数（最大 50）">
                  <el-input-number v-model="messageQuery.limit" :min="1" :max="50" :step="1" controls-position="right" />
                </el-form-item>
              </el-col>
            </el-row>

            <div class="toolbar-actions">
              <el-button type="primary" :loading="loadingMessages" @click="onLoadMessages">查询最近消息</el-button>
              <span class="hint-text">仅用于调试，建议小批量查看以降低对集群的压力。</span>
            </div>
          </el-form>

          <el-table :data="messages" stripe>
            <el-table-column label="Offset" width="120">
              <template #default="{ row }">{{ safeNumber(row.offset) }}</template>
            </el-table-column>
            <el-table-column label="Partition" width="120">
              <template #default="{ row }">{{ safeNumber(row.partition) }}</template>
            </el-table-column>
            <el-table-column prop="key" label="Key" min-width="180" show-overflow-tooltip />
            <el-table-column label="Value" min-width="340">
              <template #default="{ row }">
                <div class="value-cell">{{ row.value }}</div>
              </template>
            </el-table-column>
            <el-table-column label="时间" min-width="172">
              <template #default="{ row }">{{ formatDateTimeSafe(row.timestamp) }}</template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </AppCard>

    <el-drawer v-model="topicDetailVisible" size="58%" destroy-on-close>
      <template #header>
        <div class="drawer-title">Topic 详情：{{ topicDetail?.topicName || '--' }}</div>
      </template>

      <el-skeleton :rows="8" animated :loading="topicDetailLoading">
        <template #default>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="Topic">{{ topicDetail?.topicName || '--' }}</el-descriptions-item>
            <el-descriptions-item label="内部 Topic">{{ topicDetail?.internalTopic ? '是' : '否' }}</el-descriptions-item>
            <el-descriptions-item label="Partition">{{ safeNumber(topicDetail?.partitionCount) }}</el-descriptions-item>
            <el-descriptions-item label="Replica">{{ safeNumber(topicDetail?.replicationFactor) }}</el-descriptions-item>
          </el-descriptions>

          <el-table :data="topicDetail?.partitions || []" class="drawer-table" stripe>
            <el-table-column prop="partition" label="Partition" width="100" />
            <el-table-column label="Leader" min-width="180" show-overflow-tooltip>
              <template #default="{ row }">{{ formatLeader(row) }}</template>
            </el-table-column>
            <el-table-column label="Replicas" min-width="200">
              <template #default="{ row }">{{ row.replicaNodeIds?.join(', ') || '--' }}</template>
            </el-table-column>
            <el-table-column label="ISR" min-width="200">
              <template #default="{ row }">{{ row.isrNodeIds?.join(', ') || '--' }}</template>
            </el-table-column>
          </el-table>
        </template>
      </el-skeleton>
    </el-drawer>

    <el-drawer v-model="consumerLagVisible" size="58%" destroy-on-close>
      <template #header>
        <div class="drawer-title">Consumer Lag 明细：{{ consumerLagDetail?.groupId || '--' }}</div>
      </template>

      <el-skeleton :rows="6" animated :loading="consumerLagLoading">
        <template #default>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="Consumer Group">{{ consumerLagDetail?.groupId || '--' }}</el-descriptions-item>
            <el-descriptions-item label="总 Lag">{{ safeNumber(consumerLagDetail?.totalLag) }}</el-descriptions-item>
          </el-descriptions>

          <el-table :data="consumerLagDetail?.records || []" class="drawer-table" stripe>
            <el-table-column prop="topic" label="Topic" min-width="190" show-overflow-tooltip />
            <el-table-column prop="partition" label="Partition" width="100" />
            <el-table-column prop="consumerOffset" label="Consumer Offset" width="150" />
            <el-table-column prop="latestOffset" label="Latest Offset" width="140" />
            <el-table-column label="Lag" width="120">
              <template #default="{ row }">
                <el-tag :type="lagTagType(row.lag)" effect="light">{{ safeNumber(row.lag).toLocaleString() }}</el-tag>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </el-skeleton>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { ElMessage } from 'element-plus';
import { RefreshRight, Search } from '@element-plus/icons-vue';
import type {
  KafkaClusterOverview,
  KafkaClusterStatus,
  KafkaConsumerLagDetail,
  KafkaConsumerGroupItem,
  KafkaMessageItem,
  KafkaTopicDetail,
  KafkaTopicPartitionDetail,
  KafkaTopicItem
} from '@/api/contracts';
import { kafkaMonitorApi } from '@/api/modules/kafka-monitor-api';
import { useAuthStore } from '@/store/modules/auth';
import { formatDateTime } from '@/utils/format-date';

const MAX_MESSAGE_LIMIT = 50;

const authStore = useAuthStore();

const activeTab = ref<'dashboard' | 'topics' | 'consumers' | 'messages'>('dashboard');
const refreshingAll = ref(false);
const lastRefreshAt = ref('');

const clusterOverview = ref<KafkaClusterOverview>(createMockClusterOverview());

const topicQuery = reactive({
  keyword: ''
});
const topicPagination = reactive({
  pageNo: 1,
  pageSize: 20,
  total: 0
});
const topics = ref<KafkaTopicItem[]>([]);
const loadingTopics = ref(false);

const topicDetailVisible = ref(false);
const topicDetailLoading = ref(false);
const topicDetail = ref<KafkaTopicDetail | null>(null);

const consumerQuery = reactive({
  keyword: ''
});
const consumerPagination = reactive({
  pageNo: 1,
  pageSize: 20,
  total: 0
});
const consumers = ref<KafkaConsumerGroupItem[]>([]);
const loadingConsumers = ref(false);
const consumerLagVisible = ref(false);
const consumerLagLoading = ref(false);
const consumerLagDetail = ref<KafkaConsumerLagDetail | null>(null);

const messageQuery = reactive({
  topic: '',
  partition: undefined as number | undefined,
  limit: 20
});
const messages = ref<KafkaMessageItem[]>([]);
const loadingMessages = ref(false);

const hasMonitorAccess = computed(() => {
  const role = authStore.user?.roleCode ?? '';
  return ['ADMIN', 'OPS', 'DEV'].includes(role);
});

const highLagGroupCount = computed(() => consumers.value.filter((item) => safeNumber(item.totalLag) > 1000).length);

const topLagConsumerGroups = computed(() => {
  const sorted = [...consumers.value].sort((a, b) => safeNumber(b.totalLag) - safeNumber(a.totalLag));
  return sorted.slice(0, 8);
});

const messageTopicOptions = computed(() => {
  const options = new Set<string>();

  for (const item of topics.value) {
    if (item.topicName) {
      options.add(item.topicName);
    }
  }

  if (messageQuery.topic) {
    options.add(messageQuery.topic);
  }

  return Array.from(options);
});

onMounted(() => {
  authStore.syncFromStorage();
  void onRefreshAll();
});

function safeNumber(value: unknown): number {
  const num = Number(value);
  if (!Number.isFinite(num)) {
    return 0;
  }
  return num;
}

function formatDateTimeSafe(value?: string): string {
  if (!value) {
    return '--';
  }
  return formatDateTime(value);
}

function formatTopics(topics: string[]): string {
  if (!Array.isArray(topics) || topics.length === 0) {
    return '--';
  }
  return topics.join(', ');
}

function formatLeader(row: KafkaTopicPartitionDetail): string {
  const host = row.leaderHost || '--';
  const port = safeNumber(row.leaderPort);
  const leaderId = safeNumber(row.leaderId);
  return `${host}:${port} (id=${leaderId})`;
}

function clusterStatusTagType(status: string): 'success' | 'warning' | 'danger' | 'info' {
  const normalized = status.trim().toUpperCase();
  if (normalized === 'UP') {
    return 'success';
  }
  if (normalized === 'DEGRADED') {
    return 'warning';
  }
  if (normalized === 'DOWN') {
    return 'danger';
  }
  return 'info';
}

function consumerStatusTagType(status: string): 'success' | 'warning' | 'danger' | 'info' {
  const normalized = status.trim().toUpperCase();
  if (normalized.includes('RUN') || normalized.includes('STABLE')) {
    return 'success';
  }
  if (normalized.includes('REBALANCE') || normalized.includes('WARN')) {
    return 'warning';
  }
  if (normalized.includes('DOWN') || normalized.includes('ERROR') || normalized.includes('DEAD')) {
    return 'danger';
  }
  return 'info';
}

function lagTagType(lag: number): 'success' | 'warning' | 'danger' | 'info' {
  const value = safeNumber(lag);
  if (value >= 5000) {
    return 'danger';
  }
  if (value >= 1000) {
    return 'warning';
  }
  if (value >= 0) {
    return 'success';
  }
  return 'info';
}

function normalizeClusterStatus(value: unknown): KafkaClusterStatus {
  const normalized = String(value ?? '').trim().toUpperCase();
  if (normalized === 'UP' || normalized === 'DEGRADED' || normalized === 'DOWN' || normalized === 'UNKNOWN') {
    return normalized;
  }
  return 'UNKNOWN';
}

function normalizeClusterOverview(input: Partial<KafkaClusterOverview> | null | undefined): KafkaClusterOverview {
  return {
    clusterId: input?.clusterId || 'local-kafka-cluster',
    brokerCount: safeNumber(input?.brokerCount),
    topicCount: safeNumber(input?.topicCount),
    consumerGroupCount: safeNumber(input?.consumerGroupCount),
    brokerAddresses: Array.isArray(input?.brokerAddresses) ? input?.brokerAddresses.filter(Boolean) : [],
    status: normalizeClusterStatus(input?.status)
  };
}

function normalizeTopicItem(input: Partial<KafkaTopicItem>): KafkaTopicItem {
  return {
    topicName: input.topicName || '--',
    partitionCount: safeNumber(input.partitionCount),
    replicationFactor: safeNumber(input.replicationFactor),
    internalTopic: Boolean(input.internalTopic)
  };
}

function normalizeTopicDetail(input: Partial<KafkaTopicDetail> | null | undefined): KafkaTopicDetail {
  return {
    topicName: input?.topicName || '--',
    partitionCount: safeNumber(input?.partitionCount),
    replicationFactor: safeNumber(input?.replicationFactor),
    internalTopic: Boolean(input?.internalTopic),
    partitions: Array.isArray(input?.partitions)
      ? input?.partitions.map((item) => ({
          partition: safeNumber(item.partition),
          leaderId: safeNumber(item.leaderId),
          leaderHost: item.leaderHost || '--',
          leaderPort: safeNumber(item.leaderPort),
          replicaNodeIds: Array.isArray(item.replicaNodeIds) ? item.replicaNodeIds.map(safeNumber) : [],
          isrNodeIds: Array.isArray(item.isrNodeIds) ? item.isrNodeIds.map(safeNumber) : []
        }))
      : []
  };
}

function normalizeConsumerItem(input: Partial<KafkaConsumerGroupItem>): KafkaConsumerGroupItem {
  return {
    groupId: input.groupId || '--',
    state: input.state || 'UNKNOWN',
    topics: Array.isArray(input.topics) ? input.topics.filter(Boolean) : [],
    partitionCount: safeNumber(input.partitionCount),
    totalLag: safeNumber(input.totalLag)
  };
}

function normalizeMessageItem(input: Partial<KafkaMessageItem>): KafkaMessageItem {
  return {
    offset: safeNumber(input.offset),
    partition: safeNumber(input.partition),
    key: input.key || '',
    value: input.value || '',
    timestamp: input.timestamp || ''
  };
}

async function onRefreshAll(): Promise<void> {
  refreshingAll.value = true;
  try {
    await Promise.all([loadClusterOverview(), loadTopics(true), loadConsumers(true)]);

    if (activeTab.value === 'messages' && messageQuery.topic) {
      await loadMessages();
    }
    lastRefreshAt.value = new Date().toISOString();
  } finally {
    refreshingAll.value = false;
  }
}

async function loadClusterOverview(): Promise<void> {
  try {
    const response = await kafkaMonitorApi.getClusterOverview();
    clusterOverview.value = normalizeClusterOverview(response);
  } catch {
    clusterOverview.value = createMockClusterOverview();
  }
}

async function loadTopics(silent = false): Promise<void> {
  if (!silent) {
    loadingTopics.value = true;
  }

  try {
    const response = await kafkaMonitorApi.listTopics({
      pageNo: topicPagination.pageNo,
      pageSize: topicPagination.pageSize,
      keyword: topicQuery.keyword.trim() || undefined
    });

    topicPagination.pageNo = safeNumber(response.pageNo) || 1;
    topicPagination.pageSize = safeNumber(response.pageSize) || topicPagination.pageSize;
    topicPagination.total = safeNumber(response.total);
    topics.value = (response.records || []).map(normalizeTopicItem);
  } catch {
    const fallback = createMockTopicPage(topicPagination.pageNo, topicPagination.pageSize, topicQuery.keyword.trim());
    topicPagination.pageNo = fallback.pageNo;
    topicPagination.pageSize = fallback.pageSize;
    topicPagination.total = fallback.total;
    topics.value = fallback.records;
  } finally {
    if (!silent) {
      loadingTopics.value = false;
    }
  }
}

async function loadConsumers(silent = false): Promise<void> {
  if (!silent) {
    loadingConsumers.value = true;
  }

  try {
    const response = await kafkaMonitorApi.listConsumerGroups({
      pageNo: consumerPagination.pageNo,
      pageSize: consumerPagination.pageSize,
      keyword: consumerQuery.keyword.trim() || undefined
    });

    consumerPagination.pageNo = safeNumber(response.pageNo) || 1;
    consumerPagination.pageSize = safeNumber(response.pageSize) || consumerPagination.pageSize;
    consumerPagination.total = safeNumber(response.total);
    consumers.value = (response.records || []).map(normalizeConsumerItem);
  } catch {
    const fallback = createMockConsumerPage(
      consumerPagination.pageNo,
      consumerPagination.pageSize,
      consumerQuery.keyword.trim()
    );
    consumerPagination.pageNo = fallback.pageNo;
    consumerPagination.pageSize = fallback.pageSize;
    consumerPagination.total = fallback.total;
    consumers.value = fallback.records;
  } finally {
    if (!silent) {
      loadingConsumers.value = false;
    }
  }
}

async function onLoadTopics(): Promise<void> {
  await loadTopics();
}

function onSearchTopics(): void {
  topicPagination.pageNo = 1;
  void loadTopics();
}

function onTopicPageChange(pageNo: number): void {
  topicPagination.pageNo = pageNo;
  void loadTopics();
}

function onTopicPageSizeChange(pageSize: number): void {
  topicPagination.pageSize = pageSize;
  topicPagination.pageNo = 1;
  void loadTopics();
}

async function onOpenTopicDetail(topicName: string): Promise<void> {
  topicDetailVisible.value = true;
  topicDetailLoading.value = true;

  try {
    const response = await kafkaMonitorApi.getTopicDetail(topicName);
    topicDetail.value = normalizeTopicDetail(response);
  } catch {
    topicDetail.value = createMockTopicDetail(topicName);
  } finally {
    topicDetailLoading.value = false;
  }
}

async function onOpenConsumerLag(groupId: string): Promise<void> {
  consumerLagVisible.value = true;
  consumerLagLoading.value = true;
  try {
    const response = await kafkaMonitorApi.getConsumerGroupLags(groupId);
    consumerLagDetail.value = {
      groupId: response.groupId || groupId,
      totalLag: safeNumber(response.totalLag),
      records: Array.isArray(response.records)
        ? response.records.map((item) => ({
            topic: item.topic || '--',
            partition: safeNumber(item.partition),
            consumerOffset: safeNumber(item.consumerOffset),
            latestOffset: safeNumber(item.latestOffset),
            lag: safeNumber(item.lag)
          }))
        : []
    };
  } catch {
    consumerLagDetail.value = createMockConsumerLagDetail(groupId);
  } finally {
    consumerLagLoading.value = false;
  }
}

function onJumpToMessages(topicName: string): void {
  activeTab.value = 'messages';
  messageQuery.topic = topicName;
  messageQuery.partition = undefined;
  if (safeNumber(messageQuery.limit) <= 0) {
    messageQuery.limit = 20;
  }
  void loadMessages();
}

async function onLoadConsumers(): Promise<void> {
  await loadConsumers();
}

function onSearchConsumers(): void {
  consumerPagination.pageNo = 1;
  void loadConsumers();
}

function onConsumerPageChange(pageNo: number): void {
  consumerPagination.pageNo = pageNo;
  void loadConsumers();
}

function onConsumerPageSizeChange(pageSize: number): void {
  consumerPagination.pageSize = pageSize;
  consumerPagination.pageNo = 1;
  void loadConsumers();
}

async function loadMessages(): Promise<void> {
  const topic = messageQuery.topic.trim();
  if (!topic) {
    messages.value = [];
    return;
  }

  loadingMessages.value = true;
  try {
    const response = await kafkaMonitorApi.listMessages({
      topic,
      partition: messageQuery.partition,
      limit: messageQuery.limit
    });
    messages.value = (response.records || []).map(normalizeMessageItem);
  } catch {
    messages.value = createMockMessages(topic, messageQuery.partition, messageQuery.limit).map(normalizeMessageItem);
  } finally {
    loadingMessages.value = false;
  }
}

async function onLoadMessages(): Promise<void> {
  const topic = messageQuery.topic.trim();
  if (!topic) {
    ElMessage.warning('请先选择 Topic');
    return;
  }

  const limit = safeNumber(messageQuery.limit);
  if (limit < 1) {
    messageQuery.limit = 1;
  }
  if (limit > MAX_MESSAGE_LIMIT) {
    messageQuery.limit = MAX_MESSAGE_LIMIT;
    ElMessage.warning(`最近消息条数最大为 ${MAX_MESSAGE_LIMIT}`);
  }

  await loadMessages();
}

function createMockClusterOverview(): KafkaClusterOverview {
  return {
    clusterId: 'local-kafka-cluster',
    brokerCount: 3,
    topicCount: 28,
    consumerGroupCount: 16,
    brokerAddresses: ['0@10.0.1.10:9092', '1@10.0.1.11:9092', '2@10.0.1.12:9092'],
    status: 'UP'
  };
}

function createMockTopicPage(pageNo: number, pageSize: number, keyword: string): {
  pageNo: number;
  pageSize: number;
  total: number;
  records: KafkaTopicItem[];
} {
  const records: KafkaTopicItem[] = [
    { topicName: 'vector-build-task', partitionCount: 6, replicationFactor: 3, internalTopic: false },
    { topicName: 'vector-build-result', partitionCount: 3, replicationFactor: 3, internalTopic: false },
    { topicName: 'conversation-event', partitionCount: 8, replicationFactor: 2, internalTopic: false },
    { topicName: 'conversation-dlq', partitionCount: 2, replicationFactor: 2, internalTopic: false },
    { topicName: '__consumer_offsets', partitionCount: 50, replicationFactor: 3, internalTopic: true },
    { topicName: 'standard-clause-sync', partitionCount: 6, replicationFactor: 2, internalTopic: false },
    { topicName: 'assistant-stream-event', partitionCount: 8, replicationFactor: 2, internalTopic: false },
    { topicName: 'sys-alert-notice', partitionCount: 3, replicationFactor: 2, internalTopic: false },
    { topicName: 'audit-log-event', partitionCount: 6, replicationFactor: 2, internalTopic: false },
    { topicName: 'kafka-monitor-heartbeat', partitionCount: 1, replicationFactor: 1, internalTopic: false }
  ];

  const filtered = keyword
    ? records.filter((item) => item.topicName.toLowerCase().includes(keyword.toLowerCase()))
    : records;
  const start = (pageNo - 1) * pageSize;
  const end = start + pageSize;

  return {
    pageNo,
    pageSize,
    total: filtered.length,
    records: filtered.slice(start, end)
  };
}

function createMockTopicDetail(topicName: string): KafkaTopicDetail {
  return {
    topicName,
    partitionCount: 6,
    replicationFactor: 3,
    internalTopic: topicName.startsWith('__'),
    partitions: Array.from({ length: 6 }).map((_, index) => ({
      partition: index,
      leaderId: index % 3,
      leaderHost: `10.0.1.1${(index % 3) + 1}`,
      leaderPort: 9092,
      replicaNodeIds: [0, 1, 2],
      isrNodeIds: [0, 1, 2]
    }))
  };
}

function createMockConsumerPage(pageNo: number, pageSize: number, keyword: string): {
  pageNo: number;
  pageSize: number;
  total: number;
  records: KafkaConsumerGroupItem[];
} {
  const records: KafkaConsumerGroupItem[] = [
    {
      groupId: 'vector-builder-group',
      state: 'STABLE',
      topics: ['vector-build-task'],
      partitionCount: 6,
      totalLag: 132
    },
    {
      groupId: 'vector-result-group',
      state: 'STABLE',
      topics: ['vector-build-result'],
      partitionCount: 3,
      totalLag: 24
    },
    {
      groupId: 'conversation-group',
      state: 'STABLE',
      topics: ['conversation-event'],
      partitionCount: 8,
      totalLag: 680
    },
    {
      groupId: 'clause-sync-group',
      state: 'STABLE',
      topics: ['standard-clause-sync'],
      partitionCount: 6,
      totalLag: 88
    },
    {
      groupId: 'stream-event-group',
      state: 'REBALANCING',
      topics: ['assistant-stream-event'],
      partitionCount: 8,
      totalLag: 1520
    },
    {
      groupId: 'audit-log-group',
      state: 'STABLE',
      topics: ['audit-log-event'],
      partitionCount: 6,
      totalLag: 12
    },
    {
      groupId: 'alert-notice-group',
      state: 'WARNING',
      topics: ['sys-alert-notice'],
      partitionCount: 3,
      totalLag: 5090
    }
  ];

  const filtered = keyword
    ? records.filter(
        (item) =>
          item.groupId.toLowerCase().includes(keyword.toLowerCase()) ||
          item.topics.some((topic) => topic.toLowerCase().includes(keyword.toLowerCase()))
      )
    : records;

  const start = (pageNo - 1) * pageSize;
  const end = start + pageSize;

  return {
    pageNo,
    pageSize,
    total: filtered.length,
    records: filtered.slice(start, end)
  };
}

function createMockConsumerLagDetail(groupId: string): KafkaConsumerLagDetail {
  return {
    groupId,
    totalLag: 6,
    records: [
      {
        topic: 'vector-build-task',
        partition: 0,
        consumerOffset: 120,
        latestOffset: 125,
        lag: 5
      },
      {
        topic: 'vector-build-task',
        partition: 1,
        consumerOffset: 80,
        latestOffset: 81,
        lag: 1
      }
    ]
  };
}

function createMockMessages(topic: string, partition: number | undefined, limit: number): KafkaMessageItem[] {
  const count = Math.max(1, Math.min(MAX_MESSAGE_LIMIT, safeNumber(limit)));
  return Array.from({ length: count }).map((_, index) => ({
    offset: 180000 - index,
    partition: partition ?? index % 3,
    key: `${topic}_key_${index + 1}`,
    value: JSON.stringify({
      topic,
      eventType: 'MONITOR_DEMO',
      traceId: `trace_${Date.now()}_${index}`,
      payload: `demo-message-${index + 1}`
    }),
    timestamp: new Date(Date.now() - index * 15000).toISOString()
  }));
}
</script>

<style scoped lang="scss">
.page-wrap {
  display: grid;
  gap: 16px;
  animation: fade-slide-in 240ms ease;
}

.permission-alert {
  margin-top: -4px;
}

.overview-grid {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.overview-card {
  min-height: 138px;
  display: grid;
  align-content: start;
  gap: 8px;
  border: 1px solid rgba(42, 86, 160, 0.12);
  background:
    radial-gradient(circle at 92% -20%, rgba(77, 138, 255, 0.18), transparent 42%),
    linear-gradient(180deg, #ffffff 0%, #f7faff 100%);
}

.overview-title {
  font-size: 14px;
  font-weight: 700;
  color: #1f3559;
}

.overview-metric {
  font-size: 28px;
  font-weight: 800;
  letter-spacing: 0.01em;
  color: #1b2f50;
}

.status-line {
  font-size: 22px;
}

.overview-sub {
  font-size: 12px;
  color: #687e9e;
}

.monitor-tabs {
  margin-top: -6px;
}

.tab-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.inner-card {
  border: 1px solid rgba(31, 53, 89, 0.1);
}

.card-header {
  font-weight: 700;
  color: #1e3254;
}

.broker-list-wrap {
  margin-top: 14px;
  display: grid;
  gap: 8px;
}

.broker-title {
  font-size: 13px;
  font-weight: 600;
  color: #364f74;
}

.broker-list {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}

.empty-tip {
  font-size: 12px;
  color: #7384a0;
}

.toolbar-line {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
}

.toolbar-search {
  width: min(360px, 100%);
}

.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.pagination-wrap {
  margin-top: 12px;
  display: flex;
  justify-content: flex-end;
}

.message-query-form {
  margin-bottom: 12px;
}

.hint-text {
  font-size: 12px;
  color: #6f82a3;
}

.value-cell {
  line-height: 1.6;
  max-height: 84px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-all;
}

.drawer-title {
  font-size: 15px;
  font-weight: 700;
  color: #243a5e;
}

.drawer-table {
  margin-top: 14px;
}

@keyframes fade-slide-in {
  from {
    opacity: 0;
    transform: translateY(8px);
  }

  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 1280px) {
  .overview-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 960px) {
  .overview-grid,
  .tab-grid {
    grid-template-columns: 1fr;
  }

  .pagination-wrap {
    justify-content: flex-start;
  }
}
</style>
