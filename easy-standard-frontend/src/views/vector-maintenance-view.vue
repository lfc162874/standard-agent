<template>
  <div class="page-wrap">
    <AppPageHeader
      title="向量数据维护模块"
      description="已接入向量维护后端接口：支持构建任务、任务追踪、索引版本管理、Alias切换与单条来源重建。"
    >
      <template #actions>
        <el-button @click="goToAssistant">
          <el-icon><Back /></el-icon>
          返回标准问答
        </el-button>
      </template>
    </AppPageHeader>

    <div class="overview-grid">
      <AppCard class="overview-card">
        <div class="overview-head">
          <span class="overview-icon icon-meta"><el-icon><Collection /></el-icon></span>
          <div>
            <div class="overview-title">标准元数据</div>
            <div class="overview-sub">当前Alias版本文档量</div>
          </div>
        </div>
        <div class="overview-metric">{{ metaCurrentDocCount.toLocaleString() }}</div>
        <div class="overview-tag">{{ metaCurrentLabel }}</div>
      </AppCard>

      <AppCard class="overview-card">
        <div class="overview-head">
          <span class="overview-icon icon-clause"><el-icon><Document /></el-icon></span>
          <div>
            <div class="overview-title">标准条款</div>
            <div class="overview-sub">当前Alias版本文档量</div>
          </div>
        </div>
        <div class="overview-metric">{{ clauseCurrentDocCount.toLocaleString() }}</div>
        <div class="overview-tag">{{ clauseCurrentLabel }}</div>
      </AppCard>

      <AppCard class="overview-card">
        <div class="overview-head">
          <span class="overview-icon icon-task"><el-icon><Files /></el-icon></span>
          <div>
            <div class="overview-title">最近任务</div>
            <div class="overview-sub">构建任务状态</div>
          </div>
        </div>
        <div class="overview-metric metric-status">{{ latestTask ? statusLabel(latestTask.status) : '暂无任务' }}</div>
        <div class="overview-tag">{{ latestTask ? latestTask.taskNo : '点击“开始构建”提交任务' }}</div>
      </AppCard>
    </div>

    <AppCard>
      <template #header>
        <div class="card-header">
          <span>构建任务控制台</span>
          <el-tag :type="runningStatusTag.type" effect="light">{{ runningStatusTag.label }}</el-tag>
        </div>
      </template>

      <el-alert
        v-if="!isAdmin"
        class="permission-alert"
        type="warning"
        show-icon
        :closable="false"
        title="当前账号非管理员，仅可查看任务与版本状态，无法执行构建/切换/重建操作。"
      />

      <el-form label-position="top" class="build-form">
        <el-row :gutter="16">
          <el-col :xl="8" :md="12" :xs="24">
            <el-form-item label="目标索引类型">
              <el-select v-model="buildForm.indexType">
                <el-option label="标准元数据（META）" value="META" />
                <el-option label="标准条款（CLAUSE）" value="CLAUSE" />
              </el-select>
            </el-form-item>
          </el-col>

          <el-col :xl="8" :md="12" :xs="24">
            <el-form-item label="构建模式">
              <el-radio-group v-model="buildForm.buildMode">
                <el-radio-button label="FULL">全量重建</el-radio-button>
                <el-radio-button label="INCREMENTAL">增量更新</el-radio-button>
              </el-radio-group>
            </el-form-item>
          </el-col>

          <el-col :xl="8" :md="12" :xs="24">
            <el-form-item label="构建完成后自动切换Alias">
              <div class="auto-switch-wrap">
                <el-switch v-model="buildForm.autoSwitchAlias" />
                <span class="switch-tip">{{ buildForm.autoSwitchAlias ? '开启' : '关闭' }}</span>
              </div>
            </el-form-item>
          </el-col>
        </el-row>

        <el-row :gutter="16">
          <el-col :span="24">
            <el-form-item label="操作">
              <div class="action-row">
                <el-button type="primary" :loading="startingBuild" @click="onStartBuild">
                  <el-icon><Opportunity /></el-icon>
                  开始构建
                </el-button>
                <el-button :loading="refreshingTask" @click="onRefreshTaskStatus">
                  <el-icon><RefreshRight /></el-icon>
                  刷新任务状态
                </el-button>
                <el-button @click="onClearTaskSelection">
                  <el-icon><SwitchButton /></el-icon>
                  清空当前选择
                </el-button>
              </div>
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>

      <div class="progress-wrap">
        <div class="progress-meta">
          <span>当前阶段：{{ currentStageLabel }}</span>
          <span>已处理：{{ handledRows.toLocaleString() }} / {{ totalRows.toLocaleString() }}</span>
        </div>

        <div class="task-meta" v-if="displayTask">
          <span>任务号：{{ displayTask.taskNo }}</span>
          <span>任务类型：{{ indexTypeLabel(displayTask.indexType) }} · {{ buildModeLabel(displayTask.buildMode) }}</span>
          <span>目标索引：{{ displayTask.targetIndexName || '--' }}</span>
          <span>开始时间：{{ formatDateTimeSafe(displayTask.startedAt || displayTask.createdAt) }}</span>
        </div>

        <div class="task-meta empty-task" v-else>
          暂无任务，请先提交构建任务。
        </div>

        <el-progress :percentage="progressPercent" :status="progressStatus" :stroke-width="14" striped striped-flow />
      </div>

      <el-steps :active="activeStep" align-center finish-status="success" class="steps-wrap">
        <el-step v-for="step in buildSteps" :key="step" :title="step" />
      </el-steps>
    </AppCard>

    <AppCard>
      <template #header>
        <div class="card-header">
          <span>构建任务列表</span>
          <el-button text type="primary" :loading="loadingTasks" @click="onRefreshTaskStatus">
            <el-icon><RefreshRight /></el-icon>
            刷新
          </el-button>
        </div>
      </template>

      <el-table :data="tasks" stripe>
        <el-table-column prop="taskNo" label="任务号" min-width="230" show-overflow-tooltip />
        <el-table-column label="索引类型" width="120">
          <template #default="{ row }">{{ indexTypeLabel(row.indexType) }}</template>
        </el-table-column>
        <el-table-column label="构建模式" width="120">
          <template #default="{ row }">{{ buildModeLabel(row.buildMode) }}</template>
        </el-table-column>
        <el-table-column prop="targetIndexName" label="目标索引" min-width="180" show-overflow-tooltip />
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" effect="light">
              {{ statusLabel(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="进度" min-width="170">
          <template #default="{ row }">
            <div class="table-progress-cell">
              <el-progress
                :percentage="normalizeProgress(row.progressPercent)"
                :stroke-width="8"
                :status="taskProgressStatus(row.status)"
              />
            </div>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" min-width="172">
          <template #default="{ row }">{{ formatDateTimeSafe(row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button
              text
              type="primary"
              :loading="taskDetailLoadingNo === row.taskNo"
              @click="onSelectTask(row.taskNo)"
            >
              详情
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </AppCard>

    <AppCard>
      <template #header>
        <div class="card-header">
          <span>索引版本管理</span>
          <el-button text type="primary" :loading="loadingVersions" @click="onRefreshVersions">
            <el-icon><RefreshRight /></el-icon>
            刷新
          </el-button>
        </div>
      </template>

      <el-table :data="indexVersions" stripe>
        <el-table-column label="索引类型" width="120">
          <template #default="{ row }">{{ indexTypeLabel(row.indexType) }}</template>
        </el-table-column>
        <el-table-column prop="indexName" label="索引名称" min-width="220" show-overflow-tooltip />
        <el-table-column prop="aliasName" label="Alias名称" min-width="180" show-overflow-tooltip />
        <el-table-column label="版本" width="100">
          <template #default="{ row }">v{{ row.versionNo }}</template>
        </el-table-column>
        <el-table-column label="文档量" width="130">
          <template #default="{ row }">{{ safeNumber(row.docCount).toLocaleString() }}</template>
        </el-table-column>
        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="row.isCurrent === 1 ? 'success' : 'info'" effect="light">
              {{ row.isCurrent === 1 ? 'CURRENT' : row.status || 'READY' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="切换时间" min-width="172">
          <template #default="{ row }">{{ formatDateTimeSafe(row.switchedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button
              text
              type="primary"
              :disabled="row.isCurrent === 1"
              :loading="aliasSwitchingKey === aliasKey(row)"
              @click="onSwitchAlias(row)"
            >
              切换Alias
            </el-button>
          </template>
        </el-table-column>
      </el-table>
    </AppCard>

    <AppCard>
      <template #header>
        <div class="card-header">
          <span>元数据分页勾选（批量构建）</span>
          <el-tag type="warning" effect="light">最多 500 条</el-tag>
        </div>
      </template>

      <div class="meta-toolbar">
        <el-input
          v-model="metaQuery.keyword"
          clearable
          class="meta-search"
          placeholder="按 sourceId / 标准号 / 标准名称搜索"
          @keyup.enter="onSearchMetaSources"
          @clear="onSearchMetaSources"
        />
        <div class="meta-toolbar-actions">
          <el-button :loading="loadingMetaSources" @click="onSearchMetaSources">
            <el-icon><RefreshRight /></el-icon>
            查询
          </el-button>
          <el-button :disabled="selectedMetaCount === 0" @click="onClearMetaSelection">清空勾选</el-button>
          <el-button type="primary" :loading="batchBuildingMeta" @click="onBatchBuildMeta">
            批量构建（{{ selectedMetaCount }}）
          </el-button>
        </div>
      </div>

      <el-table
        ref="metaTableRef"
        :data="metaSources"
        stripe
        row-key="sourceId"
        @selection-change="onMetaSelectionChange"
      >
        <el-table-column type="selection" width="48" />
        <el-table-column prop="sourceId" label="sourceId" min-width="220" show-overflow-tooltip />
        <el-table-column prop="standardNo" label="标准号" min-width="160" show-overflow-tooltip />
        <el-table-column prop="standardName" label="标准名称" min-width="260" show-overflow-tooltip />
        <el-table-column label="更新时间" min-width="172">
          <template #default="{ row }">{{ formatDateTimeSafe(row.updateTime) }}</template>
        </el-table-column>
      </el-table>

      <div class="meta-pagination-wrap">
        <div class="meta-selection-tip">已勾选 {{ selectedMetaCount }} 条（可跨页累积）</div>
        <el-pagination
          v-model:current-page="metaPagination.pageNo"
          v-model:page-size="metaPagination.pageSize"
          background
          layout="total, sizes, prev, pager, next, jumper"
          :page-sizes="[10, 20, 50, 100]"
          :total="metaPagination.total"
          @current-change="onMetaPageChange"
          @size-change="onMetaPageSizeChange"
        />
      </div>
    </AppCard>

    <div class="grid-two">
      <AppCard>
        <template #header>
          <div class="card-header">
            <span>单条来源重建</span>
            <el-tag type="warning" effect="light">管理员操作</el-tag>
          </div>
        </template>

        <el-form label-position="top" class="mini-form" @submit.prevent>
          <el-row :gutter="12">
            <el-col :md="9" :xs="24">
              <el-form-item label="索引类型">
                <el-select v-model="reindexForm.indexType">
                  <el-option label="标准元数据（META）" value="META" />
                  <el-option label="标准条款（CLAUSE）" value="CLAUSE" />
                </el-select>
              </el-form-item>
            </el-col>

            <el-col :md="15" :xs="24">
              <el-form-item label="来源ID（sourceId）">
                <el-input
                  v-model="reindexForm.sourceId"
                  placeholder="例如：GB_T_19001-2016 或 条款ID"
                  clearable
                  @keyup.enter="onReindexSource"
                />
              </el-form-item>
            </el-col>
          </el-row>

          <div class="action-row">
            <el-button type="primary" :loading="reindexing" @click="onReindexSource">提交重建</el-button>
            <span class="hint-line">META 传标准编号；CLAUSE 传条款 id 或 clause_no。</span>
          </div>
        </el-form>
      </AppCard>

      <AppCard>
        <template #header>
          <div class="card-header">
            <span>元数据语义拼装模板</span>
            <el-tag type="info" effect="light">配置参考</el-tag>
          </div>
        </template>
        <pre class="template-block">{{ semanticTemplate }}</pre>
      </AppCard>
    </div>

    <AppCard>
      <template #header>
        <div class="card-header">
          <span>最近执行日志</span>
          <el-tag type="info" effect="light">实时记录</el-tag>
        </div>
      </template>

      <el-timeline class="log-timeline">
        <el-timeline-item v-for="item in taskLogs" :key="item.id" :timestamp="item.time" :type="item.type" hollow>
          {{ item.message }}
        </el-timeline-item>
      </el-timeline>
    </AppCard>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue';
import { isAxiosError } from 'axios';
import { ElMessage, type TableInstance } from 'element-plus';
import { useRouter } from 'vue-router';
import { Back, Collection, Document, Files, Opportunity, RefreshRight, SwitchButton } from '@element-plus/icons-vue';
import { vectorApi } from '@/api/modules/vector-api';
import type {
  VectorBuildMode,
  VectorIndexType,
  VectorIndexVersionItem,
  VectorMetaSourceItem,
  VectorTaskItem
} from '@/api/contracts';
import { useAuthStore } from '@/store/modules/auth';
import { formatDateTime } from '@/utils/format-date';

type LogType = 'success' | 'warning' | 'primary' | 'danger' | 'info';

interface TaskLogItem {
  id: string;
  time: string;
  message: string;
  type: LogType;
}

interface LoadOptions {
  silent?: boolean;
}

const authStore = useAuthStore();
const router = useRouter();
const buildSteps = ['任务提交', '任务执行', '向量写入', '索引可用', '任务完成'];

const buildForm = reactive({
  indexType: 'META' as VectorIndexType,
  buildMode: 'FULL' as VectorBuildMode,
  autoSwitchAlias: true
});

const reindexForm = reactive({
  indexType: 'META' as VectorIndexType,
  sourceId: ''
});

const tasks = ref<VectorTaskItem[]>([]);
const indexVersions = ref<VectorIndexVersionItem[]>([]);
const activeTaskNo = ref('');
const activeTaskDetail = ref<VectorTaskItem | null>(null);
const metaTableRef = ref<TableInstance>();
const metaSources = ref<VectorMetaSourceItem[]>([]);
const selectedMetaSourceIds = ref<string[]>([]);
const taskLogs = ref<TaskLogItem[]>([
  createLog('info', '页面已加载，准备同步向量构建任务与索引版本。')
]);

const metaQuery = reactive({
  keyword: ''
});

const metaPagination = reactive({
  pageNo: 1,
  pageSize: 20,
  total: 0
});

const loadingTasks = ref(false);
const loadingVersions = ref(false);
const loadingMetaSources = ref(false);
const startingBuild = ref(false);
const refreshingTask = ref(false);
const reindexing = ref(false);
const batchBuildingMeta = ref(false);
const taskDetailLoadingNo = ref('');
const aliasSwitchingKey = ref('');

const isAdmin = computed(() => authStore.user?.roleCode === 'ADMIN');
const selectedMetaCount = computed(() => selectedMetaSourceIds.value.length);

const displayTask = computed(() => {
  if (activeTaskDetail.value) {
    return activeTaskDetail.value;
  }

  if (activeTaskNo.value) {
    return tasks.value.find((item) => item.taskNo === activeTaskNo.value) ?? null;
  }

  return tasks.value[0] ?? null;
});

const progressPercent = computed(() => normalizeProgress(displayTask.value?.progressPercent));

const handledRows = computed(() => {
  const task = displayTask.value;
  if (!task) {
    return 0;
  }
  return safeNumber(task.successCount) + safeNumber(task.failCount);
});

const totalRows = computed(() => {
  const task = displayTask.value;
  if (!task) {
    return 0;
  }
  return safeNumber(task.totalCount);
});

const progressStatus = computed(() => {
  const status = displayTask.value?.status;
  if (status === 'SUCCESS') {
    return 'success' as const;
  }
  if (status === 'FAILED' || status === 'CANCELED') {
    return 'exception' as const;
  }
  return undefined;
});

const activeStep = computed(() => {
  const task = displayTask.value;
  if (!task) {
    return 0;
  }

  if (task.status === 'PENDING') {
    return 0;
  }
  if (task.status === 'RUNNING') {
    const progress = normalizeProgress(task.progressPercent);
    if (progress < 25) {
      return 1;
    }
    if (progress < 75) {
      return 2;
    }
    return 3;
  }
  if (task.status === 'SUCCESS') {
    return 4;
  }
  return 3;
});

const currentStageLabel = computed(() => {
  const task = displayTask.value;
  if (!task) {
    return '未开始';
  }

  if (task.status === 'PENDING') {
    return '任务排队中';
  }
  if (task.status === 'RUNNING') {
    const progress = normalizeProgress(task.progressPercent);
    if (progress < 25) {
      return '读取数据并分页';
    }
    if (progress < 75) {
      return '生成向量并写入';
    }
    return '收尾校验与索引可用化';
  }
  if (task.status === 'SUCCESS') {
    return '任务完成';
  }
  if (task.status === 'FAILED') {
    return '任务失败';
  }
  if (task.status === 'CANCELED') {
    return '任务已取消';
  }
  return statusLabel(task.status);
});

const runningStatusTag = computed(() => {
  const status = displayTask.value?.status;
  if (!status) {
    return { label: '待启动', type: 'info' as const };
  }
  if (status === 'PENDING' || status === 'RUNNING') {
    return { label: '运行中', type: 'warning' as const };
  }
  if (status === 'SUCCESS') {
    return { label: '已完成', type: 'success' as const };
  }
  return { label: statusLabel(status), type: 'danger' as const };
});

const latestTask = computed(() => tasks.value[0] ?? null);

const metaCurrentVersion = computed(() =>
  indexVersions.value.find((item) => item.indexType === 'META' && safeNumber(item.isCurrent) === 1)
);
const clauseCurrentVersion = computed(() =>
  indexVersions.value.find((item) => item.indexType === 'CLAUSE' && safeNumber(item.isCurrent) === 1)
);

const metaCurrentDocCount = computed(() => safeNumber(metaCurrentVersion.value?.docCount));
const clauseCurrentDocCount = computed(() => safeNumber(clauseCurrentVersion.value?.docCount));

const metaCurrentLabel = computed(() => {
  const current = metaCurrentVersion.value;
  if (!current) {
    return 'META 暂无 current 版本';
  }
  return `${current.indexName} · v${safeNumber(current.versionNo)}`;
});

const clauseCurrentLabel = computed(() => {
  const current = clauseCurrentVersion.value;
  if (!current) {
    return 'CLAUSE 暂无 current 版本';
  }
  return `${current.indexName} · v${safeNumber(current.versionNo)}`;
});

const semanticTemplate = `标准编号：{a100}
标准简写：{a100sim}

标准名称：{a298}
原文题名：{a301}
英文题名：{a302}

发布单位：{a104cn}
发布日期：{a101}
实施日期：{a205}
标准状态：{a200}
有效区域：{a203}

适用范围与摘要：
{a330}

引用标准：
{a502}

代替标准：
{a461}

被代替标准：
{a462}`;

let pollingTimer: number | undefined;
let pollingLocked = false;
let terminalTaskNotified = '';

onMounted(() => {
  authStore.syncFromStorage();
  void initializePage();
});

onBeforeUnmount(() => {
  stopTaskPolling();
});

function getTimestampLabel(): string {
  return formatDateTime(new Date());
}

function createLog(type: LogType, message: string): TaskLogItem {
  return {
    id: `${Date.now()}_${Math.random().toString(16).slice(2, 8)}`,
    time: getTimestampLabel(),
    message,
    type
  };
}

function appendLog(type: LogType, message: string): void {
  taskLogs.value = [createLog(type, message), ...taskLogs.value].slice(0, 24);
}

function safeNumber(value: unknown): number {
  const num = Number(value);
  if (!Number.isFinite(num)) {
    return 0;
  }
  return num;
}

function normalizeProgress(value: unknown): number {
  const progress = safeNumber(value);
  return Math.max(0, Math.min(100, progress));
}

function getDateMs(value?: string | null): number {
  if (!value) {
    return 0;
  }
  const dateMs = new Date(value).getTime();
  if (Number.isNaN(dateMs)) {
    return 0;
  }
  return dateMs;
}

function normalizeTask(task: VectorTaskItem): VectorTaskItem {
  return {
    ...task,
    totalCount: safeNumber(task.totalCount),
    successCount: safeNumber(task.successCount),
    failCount: safeNumber(task.failCount),
    progressPercent: normalizeProgress(task.progressPercent),
    startedAt: task.startedAt || null,
    finishedAt: task.finishedAt || null,
    lastError: task.lastError || null,
    createdAt: task.createdAt || ''
  };
}

function normalizeVersion(version: VectorIndexVersionItem): VectorIndexVersionItem {
  return {
    ...version,
    versionNo: safeNumber(version.versionNo),
    isCurrent: safeNumber(version.isCurrent),
    docCount: safeNumber(version.docCount),
    switchedAt: version.switchedAt || null,
    createdAt: version.createdAt || ''
  };
}

function normalizeMetaSource(source: VectorMetaSourceItem): VectorMetaSourceItem {
  return {
    sourceId: source.sourceId || '',
    standardNo: source.standardNo || '',
    standardName: source.standardName || '',
    updateTime: source.updateTime || ''
  };
}

function formatDateTimeSafe(value?: string | null): string {
  if (!value) {
    return '--';
  }
  return formatDateTime(value);
}

function indexTypeLabel(indexType: VectorIndexType): string {
  return indexType === 'META' ? '标准元数据' : '标准条款';
}

function buildModeLabel(mode: string): string {
  if (mode === 'FULL') {
    return '全量重建';
  }
  if (mode === 'INCREMENTAL') {
    return '增量更新';
  }
  if (mode === 'SELECTIVE') {
    return '按勾选批量';
  }
  return mode;
}

function statusLabel(status: string): string {
  if (status === 'PENDING') {
    return '排队中';
  }
  if (status === 'RUNNING') {
    return '执行中';
  }
  if (status === 'SUCCESS') {
    return '成功';
  }
  if (status === 'FAILED') {
    return '失败';
  }
  if (status === 'CANCELED') {
    return '已取消';
  }
  return status;
}

function statusTagType(status: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'SUCCESS') {
    return 'success';
  }
  if (status === 'RUNNING' || status === 'PENDING') {
    return 'warning';
  }
  if (status === 'FAILED' || status === 'CANCELED') {
    return 'danger';
  }
  return 'info';
}

function taskProgressStatus(status: string): 'success' | 'exception' | undefined {
  if (status === 'SUCCESS') {
    return 'success';
  }
  if (status === 'FAILED' || status === 'CANCELED') {
    return 'exception';
  }
  return undefined;
}

function aliasKey(row: VectorIndexVersionItem): string {
  return `${row.indexType}_${row.indexName}`;
}

function isTaskRunning(status?: string): boolean {
  return status === 'PENDING' || status === 'RUNNING';
}

function isTaskTerminal(status?: string): boolean {
  return status === 'SUCCESS' || status === 'FAILED' || status === 'CANCELED';
}

function resolveErrorMessage(error: unknown, fallback: string): string {
  if (isAxiosError<{ message?: string }>(error)) {
    const status = error.response?.status;
    if (status === 403) {
      return '仅管理员可执行向量维护操作';
    }
    if (status === 500) {
      return '系统繁忙，请稍后重试';
    }

    const message = error.response?.data?.message;
    if (message) {
      return message;
    }
  }

  if (error instanceof Error && error.message) {
    return error.message;
  }

  return fallback;
}

function ensureAdmin(): boolean {
  if (isAdmin.value) {
    return true;
  }

  const message = '仅管理员可执行向量维护操作';
  ElMessage.warning(message);
  appendLog('warning', message);
  return false;
}

function upsertTask(task: VectorTaskItem): void {
  const index = tasks.value.findIndex((item) => item.taskNo === task.taskNo);
  if (index === -1) {
    tasks.value = [task, ...tasks.value].sort((a, b) => getDateMs(b.createdAt) - getDateMs(a.createdAt));
    return;
  }

  const next = [...tasks.value];
  next[index] = task;
  tasks.value = next.sort((a, b) => getDateMs(b.createdAt) - getDateMs(a.createdAt));
}

async function initializePage(): Promise<void> {
  await Promise.all([loadTaskList({ silent: true }), loadIndexVersionList({ silent: true }), loadMetaSources({ silent: true })]);

  if (tasks.value.length > 0) {
    activeTaskNo.value = tasks.value[0].taskNo;
    await loadTaskDetail(activeTaskNo.value, { silent: true });
    appendLog('primary', `已加载 ${tasks.value.length} 条构建任务记录。`);
  } else {
    appendLog('info', '当前暂无构建任务记录。');
  }
}

async function loadTaskList(options: LoadOptions = {}): Promise<void> {
  if (!options.silent) {
    loadingTasks.value = true;
  }

  try {
    const response = await vectorApi.listTasks();
    tasks.value = response.map(normalizeTask).sort((a, b) => getDateMs(b.createdAt) - getDateMs(a.createdAt));

    if (!activeTaskNo.value && tasks.value.length > 0) {
      activeTaskNo.value = tasks.value[0].taskNo;
    }

    if (activeTaskNo.value && !tasks.value.some((item) => item.taskNo === activeTaskNo.value)) {
      activeTaskNo.value = tasks.value[0]?.taskNo ?? '';
      if (!activeTaskNo.value) {
        activeTaskDetail.value = null;
      }
    }

    if (activeTaskDetail.value && activeTaskDetail.value.taskNo !== activeTaskNo.value) {
      activeTaskDetail.value = null;
    }
  } catch (error) {
    appendLog('danger', resolveErrorMessage(error, '获取构建任务列表失败'));
  } finally {
    if (!options.silent) {
      loadingTasks.value = false;
    }
    syncTaskPolling();
  }
}

async function loadTaskDetail(taskNo: string, options: LoadOptions = {}): Promise<void> {
  if (!taskNo) {
    activeTaskDetail.value = null;
    return;
  }

  if (!options.silent) {
    taskDetailLoadingNo.value = taskNo;
  }

  try {
    const detail = normalizeTask(await vectorApi.getTask(taskNo));
    activeTaskNo.value = taskNo;
    activeTaskDetail.value = detail;
    upsertTask(detail);

    if (!options.silent && detail.lastError) {
      appendLog('warning', `任务 ${detail.taskNo} 最近错误：${detail.lastError}`);
    }
  } catch (error) {
    appendLog('danger', resolveErrorMessage(error, `获取任务详情失败：${taskNo}`));
  } finally {
    if (!options.silent) {
      taskDetailLoadingNo.value = '';
    }
    syncTaskPolling();
  }
}

async function loadIndexVersionList(options: LoadOptions = {}): Promise<void> {
  if (!options.silent) {
    loadingVersions.value = true;
  }

  try {
    const response = await vectorApi.listVersions();
    indexVersions.value = response
      .map(normalizeVersion)
      .sort((a, b) => getDateMs(b.createdAt || b.switchedAt) - getDateMs(a.createdAt || a.switchedAt));
  } catch (error) {
    appendLog('danger', resolveErrorMessage(error, '获取索引版本列表失败'));
  } finally {
    if (!options.silent) {
      loadingVersions.value = false;
    }
  }
}

function syncMetaSelectionForCurrentPage(): void {
  if (!metaTableRef.value) {
    return;
  }

  metaTableRef.value.clearSelection();
  const selectedIdSet = new Set(selectedMetaSourceIds.value);
  for (const row of metaSources.value) {
    if (selectedIdSet.has(row.sourceId)) {
      metaTableRef.value.toggleRowSelection(row, true);
    }
  }
}

async function loadMetaSources(options: LoadOptions = {}): Promise<void> {
  if (!options.silent) {
    loadingMetaSources.value = true;
  }

  try {
    const response = await vectorApi.listMetaSources({
      pageNo: metaPagination.pageNo,
      pageSize: metaPagination.pageSize,
      keyword: metaQuery.keyword.trim() || undefined
    });

    metaPagination.pageNo = safeNumber(response.pageNo) || 1;
    metaPagination.pageSize = safeNumber(response.pageSize) || metaPagination.pageSize;
    metaPagination.total = safeNumber(response.total);
    metaSources.value = (response.records || []).map(normalizeMetaSource);

    await nextTick();
    syncMetaSelectionForCurrentPage();
  } catch (error) {
    appendLog('danger', resolveErrorMessage(error, '获取元数据分页列表失败'));
  } finally {
    if (!options.silent) {
      loadingMetaSources.value = false;
    }
  }
}

function getPollingTaskNo(): string {
  if (activeTaskDetail.value && isTaskRunning(activeTaskDetail.value.status)) {
    return activeTaskDetail.value.taskNo;
  }

  const selected = tasks.value.find((item) => item.taskNo === activeTaskNo.value);
  if (selected && isTaskRunning(selected.status)) {
    return selected.taskNo;
  }

  const running = tasks.value.find((item) => isTaskRunning(item.status));
  return running?.taskNo ?? '';
}

function startTaskPolling(): void {
  if (pollingTimer) {
    return;
  }

  pollingTimer = window.setInterval(() => {
    void pollTaskStatus();
  }, 3000);
}

function stopTaskPolling(): void {
  if (!pollingTimer) {
    return;
  }

  window.clearInterval(pollingTimer);
  pollingTimer = undefined;
}

function syncTaskPolling(): void {
  const taskNo = getPollingTaskNo();
  if (!taskNo) {
    stopTaskPolling();
    return;
  }

  startTaskPolling();
}

async function pollTaskStatus(): Promise<void> {
  if (pollingLocked) {
    return;
  }

  const taskNo = getPollingTaskNo();
  if (!taskNo) {
    stopTaskPolling();
    return;
  }

  pollingLocked = true;
  try {
    await loadTaskList({ silent: true });
    await loadTaskDetail(taskNo, { silent: true });

    const task = tasks.value.find((item) => item.taskNo === taskNo) ?? activeTaskDetail.value;
    if (task && isTaskTerminal(task.status)) {
      if (terminalTaskNotified !== task.taskNo) {
        terminalTaskNotified = task.taskNo;
        appendLog(task.status === 'SUCCESS' ? 'success' : 'warning', `任务 ${task.taskNo} 状态更新为 ${statusLabel(task.status)}。`);
      }

      stopTaskPolling();
      if (task.status === 'SUCCESS') {
        await loadIndexVersionList({ silent: true });
      }
    }
  } finally {
    pollingLocked = false;
  }
}

async function onStartBuild(): Promise<void> {
  if (!ensureAdmin()) {
    return;
  }

  startingBuild.value = true;
  terminalTaskNotified = '';

  try {
    const response = await vectorApi.startBuild({
      indexType: buildForm.indexType,
      buildMode: buildForm.buildMode,
      autoSwitchAlias: buildForm.autoSwitchAlias
    });

    activeTaskNo.value = response.taskNo;
    appendLog(
      'primary',
      `任务已提交：${response.taskNo}（${indexTypeLabel(buildForm.indexType)} · ${buildModeLabel(buildForm.buildMode)}）`
    );
    ElMessage.success(`构建任务已提交：${response.taskNo}`);

    await loadTaskList({ silent: true });
    await loadTaskDetail(response.taskNo, { silent: true });
    syncTaskPolling();
  } catch (error) {
    appendLog('danger', resolveErrorMessage(error, '提交构建任务失败'));
  } finally {
    startingBuild.value = false;
  }
}

async function onRefreshTaskStatus(): Promise<void> {
  refreshingTask.value = true;
  try {
    await loadTaskList({ silent: true });

    const nextTaskNo = activeTaskNo.value || tasks.value[0]?.taskNo;
    if (nextTaskNo) {
      await loadTaskDetail(nextTaskNo, { silent: true });
    }

    appendLog('info', '任务状态已刷新。');
  } finally {
    refreshingTask.value = false;
  }
}

function onClearTaskSelection(): void {
  activeTaskNo.value = '';
  activeTaskDetail.value = null;
  stopTaskPolling();
  appendLog('info', '已清空当前任务选择。');
}

async function onSelectTask(taskNo: string): Promise<void> {
  await loadTaskDetail(taskNo);
}

async function onRefreshVersions(): Promise<void> {
  await loadIndexVersionList();
  appendLog('info', '索引版本列表已刷新。');
}

async function onSwitchAlias(row: VectorIndexVersionItem): Promise<void> {
  if (!ensureAdmin()) {
    return;
  }
  if (safeNumber(row.isCurrent) === 1) {
    return;
  }

  const key = aliasKey(row);
  aliasSwitchingKey.value = key;
  try {
    const response = await vectorApi.switchAlias({
      indexType: row.indexType,
      targetIndexName: row.indexName
    });

    appendLog('success', `${indexTypeLabel(row.indexType)} alias 已切换到 ${response.currentIndexName}`);
    ElMessage.success(`Alias 已切换到 ${response.currentIndexName}`);

    await loadIndexVersionList({ silent: true });
  } catch (error) {
    appendLog('danger', resolveErrorMessage(error, '切换Alias失败'));
  } finally {
    aliasSwitchingKey.value = '';
  }
}

async function onReindexSource(): Promise<void> {
  if (!ensureAdmin()) {
    return;
  }

  const sourceId = reindexForm.sourceId.trim();
  if (!sourceId) {
    ElMessage.warning('请先输入 sourceId');
    return;
  }

  reindexing.value = true;
  try {
    await vectorApi.reindexSource({
      indexType: reindexForm.indexType,
      sourceId
    });

    appendLog('success', `已提交单条重建：${indexTypeLabel(reindexForm.indexType)} · ${sourceId}`);
    ElMessage.success('单条重建任务已提交');
    reindexForm.sourceId = '';
  } catch (error) {
    appendLog('danger', resolveErrorMessage(error, '提交单条重建失败'));
  } finally {
    reindexing.value = false;
  }
}

function onMetaSelectionChange(rows: VectorMetaSourceItem[]): void {
  const pageIdSet = new Set(metaSources.value.map((item) => item.sourceId));
  const nextSelected = new Set(selectedMetaSourceIds.value.filter((id) => !pageIdSet.has(id)));

  for (const row of rows) {
    if (row.sourceId) {
      nextSelected.add(row.sourceId);
    }
  }

  selectedMetaSourceIds.value = Array.from(nextSelected);
}

function onMetaPageChange(pageNo: number): void {
  metaPagination.pageNo = pageNo;
  void loadMetaSources();
}

function onMetaPageSizeChange(pageSize: number): void {
  metaPagination.pageSize = pageSize;
  metaPagination.pageNo = 1;
  void loadMetaSources();
}

function onSearchMetaSources(): void {
  metaPagination.pageNo = 1;
  void loadMetaSources();
}

function onClearMetaSelection(): void {
  selectedMetaSourceIds.value = [];
  if (metaTableRef.value) {
    metaTableRef.value.clearSelection();
  }
}

async function onBatchBuildMeta(): Promise<void> {
  if (!ensureAdmin()) {
    return;
  }

  const sourceIds = Array.from(new Set(selectedMetaSourceIds.value.filter((id) => id.trim().length > 0)));
  if (sourceIds.length === 0) {
    ElMessage.warning('请先勾选至少一条元数据');
    return;
  }
  if (sourceIds.length > 500) {
    ElMessage.warning(`当前勾选 ${sourceIds.length} 条，单次最多 500 条`);
    return;
  }

  batchBuildingMeta.value = true;
  terminalTaskNotified = '';
  try {
    const response = await vectorApi.reindexMetaBatch({ sourceIds });
    activeTaskNo.value = response.taskNo;

    appendLog('primary', `批量重建任务已提交：${response.taskNo}（共 ${sourceIds.length} 条）`);
    ElMessage.success(`批量构建任务已提交：${response.taskNo}`);
    selectedMetaSourceIds.value = [];

    await loadTaskList({ silent: true });
    await loadTaskDetail(response.taskNo, { silent: true });
    await nextTick();
    syncMetaSelectionForCurrentPage();
    syncTaskPolling();
  } catch (error) {
    appendLog('danger', resolveErrorMessage(error, '提交批量构建任务失败'));
  } finally {
    batchBuildingMeta.value = false;
  }
}

function goToAssistant(): void {
  void router.push('/assistant');
}
</script>

<style scoped lang="scss">
.page-wrap {
  display: grid;
  gap: 16px;
  animation: fade-slide-in 240ms ease;
}

.overview-grid {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.overview-card {
  min-height: 168px;
  display: grid;
  align-content: start;
  gap: 14px;
  border: 1px solid rgba(42, 86, 160, 0.12);
  background:
    radial-gradient(circle at 92% -20%, rgba(77, 138, 255, 0.18), transparent 42%),
    linear-gradient(180deg, #ffffff 0%, #f7faff 100%);
}

.overview-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.overview-icon {
  width: 38px;
  height: 38px;
  border-radius: 12px;
  display: grid;
  place-items: center;
  color: #ffffff;
}

.overview-icon .el-icon {
  font-size: 20px;
}

.icon-meta {
  background: linear-gradient(140deg, #3b8cff, #72a7ff);
}

.icon-clause {
  background: linear-gradient(140deg, #29b0a6, #66d2c8);
}

.icon-task {
  background: linear-gradient(140deg, #8f73ff, #b39cff);
}

.overview-title {
  font-size: 16px;
  font-weight: 700;
  color: #1f3559;
}

.overview-sub {
  margin-top: 2px;
  font-size: 12px;
  color: #697d9c;
}

.overview-metric {
  font-size: 30px;
  font-weight: 800;
  letter-spacing: 0.01em;
  color: #1b2f50;
}

.metric-status {
  font-size: 26px;
}

.overview-tag {
  display: inline-flex;
  align-items: center;
  min-height: 26px;
  max-width: 100%;
  width: fit-content;
  padding: 0 10px;
  border-radius: 999px;
  font-size: 12px;
  color: #4d6180;
  background: rgba(85, 120, 183, 0.1);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.card-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-weight: 700;
  color: #1e3254;
}

.permission-alert {
  margin-bottom: 12px;
}

.build-form {
  margin-top: 2px;
}

.auto-switch-wrap {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 40px;
}

.switch-tip {
  font-size: 13px;
  color: #5a6e8d;
}

.action-row {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.progress-wrap {
  margin-top: 14px;
  padding: 14px 14px 12px;
  border-radius: 14px;
  background: rgba(242, 246, 255, 0.85);
  border: 1px solid rgba(45, 89, 162, 0.12);
}

.progress-meta {
  margin-bottom: 8px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  color: #5a6e8d;
  font-size: 13px;
}

.task-meta {
  margin-bottom: 10px;
  display: flex;
  flex-wrap: wrap;
  gap: 6px 14px;
  font-size: 12px;
  color: #4f6282;
}

.empty-task {
  color: #7a879c;
}

.steps-wrap {
  margin-top: 16px;
}

.table-progress-cell {
  max-width: 150px;
}

.meta-toolbar {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.meta-search {
  width: min(420px, 100%);
}

.meta-toolbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.meta-pagination-wrap {
  margin-top: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}

.meta-selection-tip {
  font-size: 12px;
  color: #5e7394;
}

.grid-two {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.mini-form {
  margin-top: 2px;
}

.hint-line {
  font-size: 12px;
  color: #667c9e;
}

.template-block {
  margin: 0;
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
  border-radius: 12px;
  border: 1px solid rgba(41, 74, 129, 0.14);
  background: #f7faff;
  padding: 14px;
  font-size: 13px;
  line-height: 1.7;
  color: #2a4267;
}

.log-timeline {
  padding-top: 2px;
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

@media (max-width: 1200px) {
  .overview-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 960px) {
  .overview-grid,
  .grid-two {
    grid-template-columns: 1fr;
  }

  .progress-meta {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
