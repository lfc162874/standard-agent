<template>
  <div class="page-wrap">
    <AppPageHeader title="我的标准编写任务" description="可回看历史任务，支持按状态筛选并一键进入任务驾驶舱。">
      <template #actions>
        <div class="header-actions">
          <el-button :loading="loading" @click="onRefreshTasks">
            <el-icon><RefreshRight /></el-icon>
            刷新列表
          </el-button>
          <el-button type="primary" @click="onGoAuthoringWorkbench">新建任务</el-button>
        </div>
      </template>
    </AppPageHeader>

    <div class="stats-grid">
      <AppCard class="stat-card">
        <div class="stat-label">总任务数</div>
        <div class="stat-value">{{ taskRows.length }}</div>
      </AppCard>
      <AppCard class="stat-card">
        <div class="stat-label">进行中</div>
        <div class="stat-value warning">{{ runningCount }}</div>
      </AppCard>
      <AppCard class="stat-card">
        <div class="stat-label">已完成</div>
        <div class="stat-value success">{{ successCount }}</div>
      </AppCard>
      <AppCard class="stat-card">
        <div class="stat-label">失败/取消</div>
        <div class="stat-value danger">{{ failedCount }}</div>
      </AppCard>
    </div>

    <AppCard>
      <div class="toolbar">
        <el-input v-model="keyword" class="toolbar-search" clearable placeholder="按任务号、主题、行业搜索" />
        <el-select v-model="statusFilter" class="toolbar-status" clearable placeholder="按状态筛选">
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <el-button type="danger" plain :disabled="taskRows.length === 0" @click="onClearHistory">清空任务记录</el-button>
      </div>

      <el-table v-loading="loading" :data="filteredRows" row-key="taskNo" stripe>
        <el-table-column prop="taskNo" label="任务号" min-width="210" show-overflow-tooltip />
        <el-table-column label="主题" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.detail?.topic || '--' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="行业" min-width="130" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.detail?.industry || '--' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="标准类型" min-width="130" show-overflow-tooltip>
          <template #default="{ row }">
            <span>{{ row.detail?.standardType || '--' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="112">
          <template #default="{ row }">
            <el-tag :type="taskStatusTagType(resolveRowStatus(row))" effect="light">
              {{ resolveRowStatus(row) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进度" min-width="156">
          <template #default="{ row }">
            <el-progress
              :stroke-width="8"
              :percentage="safeProgress(row.detail?.progressPercent)"
              :status="taskProgressBarStatus(resolveRowStatus(row))"
            />
          </template>
        </el-table-column>
        <el-table-column label="更新时间" min-width="170">
          <template #default="{ row }">{{ formatDateTimeSafe(row.detail?.updatedAt) }}</template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="170">
          <template #default="{ row }">{{ formatDateTimeSafe(row.detail?.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="224" fixed="right">
          <template #default="{ row }">
            <div class="action-cell">
              <el-button type="primary" link @click="onOpenTask(row.taskNo)">进入驾驶舱</el-button>
              <el-button type="danger" link @click="onRemoveTask(row.taskNo)">移除</el-button>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <el-empty v-if="!loading && taskRows.length === 0" description="暂无任务记录，先去标准编写页面创建任务。" :image-size="88" />
    </AppCard>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { RefreshRight } from '@element-plus/icons-vue';
import { useRouter } from 'vue-router';
import type { StandardAuthoringTaskDetail, StandardAuthoringTaskStatus } from '@/api/contracts';
import { standardAuthoringApi } from '@/api/modules/standard-authoring-api';
import { formatDateTime } from '@/utils/format-date';
import {
  clearStandardAuthoringTaskHistory,
  loadStandardAuthoringTaskHistory,
  removeStandardAuthoringTaskHistory,
  saveStandardAuthoringTaskHistory
} from '@/utils/standard-authoring-task-history';

const TASK_HISTORY_MAX = 30;

interface TaskRow {
  taskNo: string;
  detail: StandardAuthoringTaskDetail | null;
  loadError: string;
}

const router = useRouter();
const loading = ref(false);
const keyword = ref('');
const statusFilter = ref('');
const taskRows = ref<TaskRow[]>([]);

const statusOptions = [
  { label: '待调度', value: 'PENDING' },
  { label: '规划中', value: 'PLANNING' },
  { label: '写作中', value: 'WRITING' },
  { label: '校对中', value: 'REVIEWING' },
  { label: '编排中', value: 'COMPOSING' },
  { label: '导出中', value: 'EXPORTING' },
  { label: '已完成', value: 'SUCCESS' },
  { label: '失败', value: 'FAILED' },
  { label: '已取消', value: 'CANCELED' },
  { label: '未知/失效', value: 'UNKNOWN' }
];

const runningCount = computed(() =>
  taskRows.value.filter((item) => ['PENDING', 'PLANNING', 'WRITING', 'REVIEWING', 'COMPOSING', 'EXPORTING'].includes(resolveRowStatus(item)))
    .length
);
const successCount = computed(() => taskRows.value.filter((item) => resolveRowStatus(item) === 'SUCCESS').length);
const failedCount = computed(() =>
  taskRows.value.filter((item) => ['FAILED', 'CANCELED', 'UNKNOWN'].includes(resolveRowStatus(item))).length
);

const filteredRows = computed(() => {
  const keywordText = keyword.value.trim().toLowerCase();
  const statusText = statusFilter.value.trim();

  const rows = taskRows.value.filter((item) => {
    if (statusText && resolveRowStatus(item) !== statusText) {
      return false;
    }

    if (!keywordText) {
      return true;
    }

    return [item.taskNo, item.detail?.topic || '', item.detail?.industry || '', item.detail?.standardType || '']
      .join(' ')
      .toLowerCase()
      .includes(keywordText);
  });

  return [...rows].sort((a, b) => resolveSortTime(b) - resolveSortTime(a));
});

onMounted(() => {
  void refreshTaskRows();
});

function safeProgress(value?: number): number {
  if (typeof value !== 'number' || !Number.isFinite(value)) {
    return 0;
  }
  return Math.min(100, Math.max(0, Math.round(value)));
}

function formatDateTimeSafe(value?: string | null): string {
  if (!value) {
    return '--';
  }
  return formatDateTime(value);
}

function resolveSortTime(row: TaskRow): number {
  const timeCandidate = row.detail?.updatedAt || row.detail?.createdAt;
  if (!timeCandidate) {
    return 0;
  }
  const timestamp = new Date(timeCandidate).getTime();
  return Number.isFinite(timestamp) ? timestamp : 0;
}

function resolveRowStatus(row: TaskRow): StandardAuthoringTaskStatus | 'UNKNOWN' | string {
  if (row.detail?.status) {
    return row.detail.status;
  }
  return row.loadError ? 'UNKNOWN' : 'PENDING';
}

function taskStatusTagType(status?: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'SUCCESS') {
    return 'success';
  }
  if (status === 'FAILED' || status === 'CANCELED' || status === 'UNKNOWN') {
    return 'danger';
  }
  if (status === 'WRITING' || status === 'REVIEWING' || status === 'COMPOSING' || status === 'EXPORTING' || status === 'PLANNING') {
    return 'warning';
  }
  return 'info';
}

function taskProgressBarStatus(status?: string): '' | 'success' | 'exception' {
  if (status === 'SUCCESS') {
    return 'success';
  }
  if (status === 'FAILED' || status === 'CANCELED' || status === 'UNKNOWN') {
    return 'exception';
  }
  return '';
}

async function refreshTaskRows(): Promise<void> {
  if (loading.value) {
    return;
  }
  loading.value = true;
  try {
    const taskNos = loadStandardAuthoringTaskHistory(TASK_HISTORY_MAX);
    if (taskNos.length === 0) {
      taskRows.value = [];
      return;
    }

    const settled = await Promise.allSettled(taskNos.map((taskNo) => standardAuthoringApi.getTask(taskNo)));
    taskRows.value = settled.map((result, index) => {
      if (result.status === 'fulfilled') {
        return {
          taskNo: taskNos[index],
          detail: result.value,
          loadError: ''
        };
      }
      const message = result.reason instanceof Error ? result.reason.message : '加载失败';
      return {
        taskNo: taskNos[index],
        detail: null,
        loadError: message
      };
    });
  } finally {
    loading.value = false;
  }
}

async function onRefreshTasks(): Promise<void> {
  await refreshTaskRows();
  ElMessage.success('任务列表已刷新');
}

function onGoAuthoringWorkbench(): void {
  void router.push('/standards/authoring');
}

function onOpenTask(taskNo: string): void {
  saveStandardAuthoringTaskHistory(taskNo, TASK_HISTORY_MAX);
  void router.push({
    path: '/standards/authoring',
    query: {
      taskNo
    }
  });
}

function onRemoveTask(taskNo: string): void {
  removeStandardAuthoringTaskHistory(taskNo, TASK_HISTORY_MAX);
  taskRows.value = taskRows.value.filter((item) => item.taskNo !== taskNo);
  ElMessage.success('已从任务列表移除');
}

async function onClearHistory(): Promise<void> {
  await ElMessageBox.confirm('确认清空本地任务记录吗？仅清空前端列表，不会删除后端任务数据。', '清空确认', {
    type: 'warning',
    confirmButtonText: '确认清空',
    cancelButtonText: '取消'
  });
  clearStandardAuthoringTaskHistory();
  taskRows.value = [];
  ElMessage.success('本地任务记录已清空');
}
</script>

<style scoped lang="scss">
.page-wrap {
  display: grid;
  gap: 16px;
  animation: page-enter 220ms ease;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.stat-card {
  border: 1px solid rgba(24, 54, 100, 0.12);
  background: linear-gradient(160deg, rgba(255, 255, 255, 0.95), rgba(244, 249, 255, 0.96));
}

.stat-label {
  font-size: 12px;
  color: #6c7f9d;
}

.stat-value {
  margin-top: 8px;
  font-size: 26px;
  font-weight: 700;
  color: #1f3355;
}

.stat-value.success {
  color: #2a8b49;
}

.stat-value.warning {
  color: #b3721e;
}

.stat-value.danger {
  color: #be3a4f;
}

.toolbar {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.toolbar-search {
  width: min(360px, 100%);
}

.toolbar-status {
  width: 180px;
}

.action-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

@keyframes page-enter {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 1200px) {
  .stats-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .stats-grid {
    grid-template-columns: 1fr;
  }
}
</style>
