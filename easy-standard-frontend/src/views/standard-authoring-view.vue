<template>
  <div class="page-wrap">
    <AppPageHeader
      title="标准编写模块"
      description="以任务编排驾驶舱方式完成：任务创建、章节并行写作、智能体轨迹观察、导出交付。"
    >
      <template #actions>
        <div class="header-actions">
          <el-tag :type="streamStatusTagType" effect="light">{{ streamStatusText }}</el-tag>
          <el-button @click="onGoTaskList">我的任务</el-button>
          <el-button :disabled="!hasActiveTask" :loading="workspaceLoading" @click="onRefreshWorkspace">
            <el-icon><RefreshRight /></el-icon>
            刷新任务
          </el-button>
          <el-button type="warning" plain :disabled="!canCancelTask" :loading="cancelingTask" @click="onCancelTask">
            取消任务
          </el-button>
          <el-button type="primary" plain :disabled="!canTriggerExport" :loading="triggeringExport" @click="onTriggerExport">
            触发导出
          </el-button>
          <el-button type="success" :disabled="!canDownloadExport" @click="onDownloadExport">下载Word</el-button>
        </div>
      </template>
    </AppPageHeader>

    <section class="workflow-stage">
      <div class="card-title-row workflow-stage-header">
        <div class="card-title">智能体工作流程</div>
        <div class="trace-actions">
          <el-button text type="primary" :disabled="!hasActiveTask" :loading="tracesLoading" @click="onReloadTraces">刷新</el-button>
        </div>
      </div>

      <div v-if="agentGroups.length === 0" class="trace-empty">
        <el-empty description="暂无轨迹数据" :image-size="72" />
      </div>

      <template v-else>
        <div class="agent-lane">
          <button
            v-for="group in agentGroups"
            :key="group.agentId"
            type="button"
            class="agent-lane-card"
            :class="{ active: group.agentId === focusedAgentId }"
            @click="onFocusAgent(group.agentId)"
          >
            <div class="agent-card-head">
              <div class="agent-logo" :style="{ '--logo-color': group.logoColor }">{{ group.logoText }}</div>
              <div class="agent-card-meta">
                <div class="agent-card-name">{{ group.agentName }}</div>
                <div class="agent-card-sub">执行 {{ group.traces.length }} 次</div>
              </div>
            </div>
            <div class="agent-card-foot">
              <el-tag :type="traceStatusTagType(group.latestStatus)" effect="light">{{ group.latestStatus }}</el-tag>
              <span class="agent-card-time">{{ formatDateTimeSafe(group.latestAt) }}</span>
            </div>
          </button>
        </div>

        <div v-if="focusedAgent && focusedTrace" class="agent-detail-panel">
          <div class="agent-detail-head">
            <div class="agent-detail-left">
              <div class="agent-logo small" :style="{ '--logo-color': focusedAgent.logoColor }">{{ focusedAgent.logoText }}</div>
              <div class="agent-collapse-meta">
                <div class="agent-collapse-name">{{ focusedAgent.agentName }}</div>
                <div class="agent-collapse-sub">
                  <span>AgentKey：{{ focusedAgent.agentKey }}</span>
                  <span>节点数：{{ focusedAgent.workflowTraces.length }}</span>
                </div>
              </div>
            </div>
            <el-tag :type="traceStatusTagType(focusedAgent.latestStatus)" effect="light">{{ focusedAgent.latestStatus }}</el-tag>
          </div>

          <div v-if="focusedAgent.workflowTraces.length > 1" class="step-switcher">
            <button
              v-for="(trace, index) in focusedAgent.workflowTraces"
              :key="trace.id"
              type="button"
              class="step-chip"
              :class="{ active: focusedTrace.id === trace.id }"
              @click="onSelectAgentTrace(trace.id)"
            >
              步骤{{ index + 1 }}
            </button>
          </div>

          <div class="workflow-item focus">
            <div class="workflow-top">
              <div class="workflow-step">步骤 {{ focusedTraceIndex + 1 }}</div>
              <div class="workflow-tags">
                <el-tag :type="traceStatusTagType(focusedTrace.status)" effect="light">{{ focusedTrace.status }}</el-tag>
                <span class="workflow-time">{{ formatDateTimeSafe(focusedTrace.startedAt || focusedTrace.updatedAt) }}</span>
                <span class="workflow-time">耗时 {{ formatDuration(focusedTrace.durationMs) }}</span>
              </div>
            </div>

            <div v-if="focusedTrace.sectionNo || focusedTrace.sectionTitle" class="workflow-section">
              章节：{{ focusedTrace.sectionNo || '--' }} {{ focusedTrace.sectionTitle || '' }}
            </div>

            <div v-if="focusedTrace.inputSummary" class="workflow-line"><strong>输入：</strong>{{ focusedTrace.inputSummary }}</div>
            <div v-if="focusedTrace.outputSummary" class="workflow-line"><strong>输出：</strong>{{ focusedTrace.outputSummary }}</div>

            <div v-if="focusedTrace.parsedThinking" class="thinking-box">
              <div class="thinking-title">思考过程</div>
              <div class="thinking-grid">
                <div v-if="focusedTrace.parsedThinking.stage" class="thinking-item">
                  <span>stage</span>
                  <p>{{ focusedTrace.parsedThinking.stage }}</p>
                </div>
                <div v-if="focusedTrace.parsedThinking.objective" class="thinking-item">
                  <span>objective</span>
                  <p>{{ focusedTrace.parsedThinking.objective }}</p>
                </div>
                <div v-if="focusedTrace.parsedThinking.strategy" class="thinking-item">
                  <span>strategy</span>
                  <p>{{ focusedTrace.parsedThinking.strategy }}</p>
                </div>
                <div v-if="focusedTrace.parsedThinking.decision" class="thinking-item">
                  <span>decision</span>
                  <p>{{ focusedTrace.parsedThinking.decision }}</p>
                </div>
                <div v-if="focusedTrace.parsedThinking.resultPreview" class="thinking-item">
                  <span>resultPreview</span>
                  <p>{{ focusedTrace.parsedThinking.resultPreview }}</p>
                </div>
              </div>
            </div>

            <div v-if="focusedTrace.errorMessage" class="trace-error"><strong>错误：</strong>{{ focusedTrace.errorMessage }}</div>
          </div>
        </div>
      </template>
    </section>

    <div class="authoring-grid">
      <AppCard class="left-panel">
        <div class="panel-title">新建标准编写任务</div>
        <el-form ref="formRef" :model="createForm" :rules="formRules" label-position="top">
          <el-form-item label="标准主题" prop="topic">
            <el-input v-model="createForm.topic" clearable maxlength="255" show-word-limit placeholder="例如：电动汽车充电设备能效标准" />
          </el-form-item>
          <el-form-item label="行业" prop="industry">
            <el-input v-model="createForm.industry" clearable maxlength="128" show-word-limit placeholder="例如：新能源汽车" />
          </el-form-item>
          <el-form-item label="标准类型" prop="standardType">
            <el-input v-model="createForm.standardType" clearable maxlength="64" show-word-limit placeholder="例如：推荐性国家标准" />
          </el-form-item>

          <el-form-item label="执行模式">
            <el-radio-group v-model="createForm.mode">
              <el-radio-button label="AUTO">AUTO</el-radio-button>
              <el-radio-button label="MANUAL">MANUAL</el-radio-button>
            </el-radio-group>
          </el-form-item>

          <el-form-item label="会话ID（可选）">
            <el-input-number
              v-model="createForm.conversationId"
              :min="1"
              :step="1"
              controls-position="right"
              placeholder="绑定历史会话可选"
            />
          </el-form-item>

          <el-form-item label="关联文件（可多选，仅解析成功）">
            <el-select
              v-model="createForm.fileIds"
              class="file-selector"
              multiple
              clearable
              filterable
              remote
              reserve-keyword
              collapse-tags
              collapse-tags-tooltip
              :loading="fileOptionsLoading"
              placeholder="输入文件名筛选并选择"
              :remote-method="onSearchFileOptions"
              @focus="onFocusFileSelector"
            >
              <el-option v-for="item in fileOptions" :key="item.fileId" :label="buildFileOptionLabel(item)" :value="item.fileId" />
            </el-select>
          </el-form-item>

          <el-form-item>
            <el-checkbox v-model="createForm.autoExportWord">任务完成后自动导出Word</el-checkbox>
          </el-form-item>

          <el-button class="create-btn" type="primary" :loading="creatingTask" @click="onCreateTask">
            创建并启动任务
          </el-button>
        </el-form>

        <el-divider />

        <div class="recent-title-row">
          <div class="panel-title minor">最近任务</div>
          <el-button text type="primary" @click="onGoTaskList">查看全部</el-button>
        </div>
        <div class="recent-list">
          <button
            v-for="taskNo in recentTaskNos"
            :key="taskNo"
            type="button"
            class="recent-item"
            :class="{ active: taskNo === activeTaskNo }"
            @click="onOpenRecentTask(taskNo)"
          >
            <span>{{ taskNo }}</span>
          </button>
          <el-empty v-if="recentTaskNos.length === 0" description="暂无最近任务" :image-size="72" />
        </div>
      </AppCard>

      <div class="right-panel">
        <AppCard v-if="hasActiveTask" class="status-card">
          <div class="status-head">
            <div>
              <div class="task-no">任务号：{{ activeTaskNo }}</div>
              <div class="task-meta">当前节点：{{ formatCurrentNode(taskDetail?.currentNode) }}</div>
            </div>
            <el-tag :type="taskStatusTagType(taskDetail?.status)" effect="light">
              {{ taskDetail?.status || '--' }}
            </el-tag>
          </div>

          <el-steps :active="stepActive" :process-status="stepProcessStatus" finish-status="success" simple>
            <el-step title="待调度" />
            <el-step title="规划" />
            <el-step title="写作" />
            <el-step title="校对" />
            <el-step title="编排" />
            <el-step title="导出" />
            <el-step title="完成" />
          </el-steps>

          <div class="overview-grid">
            <div class="overview-item progress-item">
              <div class="overview-label">总体进度</div>
              <el-progress
                :percentage="safeNumber(taskDetail?.progressPercent)"
                :status="taskProgressBarStatus(taskDetail?.status)"
                :stroke-width="10"
              />
            </div>
            <div class="overview-item">
              <div class="overview-label">创建时间</div>
              <div class="overview-value">{{ formatDateTimeSafe(taskDetail?.createdAt) }}</div>
            </div>
            <div class="overview-item">
              <div class="overview-label">开始时间</div>
              <div class="overview-value">{{ formatDateTimeSafe(taskDetail?.startedAt) }}</div>
            </div>
            <div class="overview-item">
              <div class="overview-label">更新时间</div>
              <div class="overview-value">{{ formatDateTimeSafe(taskDetail?.updatedAt) }}</div>
            </div>
          </div>

          <div v-if="taskDetail?.errorMessage" class="error-banner">
            <strong>任务异常：</strong>{{ taskDetail.errorMessage }}
          </div>
          <div v-if="streamErrorMessage" class="stream-banner">
            <strong>流式提示：</strong>{{ streamErrorMessage }}
          </div>

          <div class="section-summary">
            <el-tag effect="plain">章节总数 {{ safeNumber(sectionAggregate.total) }}</el-tag>
            <el-tag type="success" effect="plain">成功 {{ safeNumber(sectionAggregate.success) }}</el-tag>
            <el-tag type="warning" effect="plain">运行中 {{ safeNumber(sectionAggregate.running) }}</el-tag>
            <el-tag type="danger" effect="plain">失败 {{ safeNumber(sectionAggregate.failed) }}</el-tag>
            <el-tag type="info" effect="plain">待处理 {{ safeNumber(sectionAggregate.pending) }}</el-tag>
          </div>
        </AppCard>

        <AppCard v-else class="empty-card">
          <el-empty description="先在左侧创建一个标准编写任务，再进入任务驾驶舱。">
            <template #image>
              <div class="empty-logo">EA</div>
            </template>
          </el-empty>
        </AppCard>

        <div class="workspace-grid">
          <AppCard class="sections-card">
            <div class="card-title-row">
              <div class="card-title">章节列表</div>
              <el-button text type="primary" :disabled="!hasActiveTask" :loading="sectionsLoading" @click="onReloadSections">刷新</el-button>
            </div>

            <el-table
              v-loading="sectionsLoading || workspaceLoading"
              class="sections-table"
              :data="sections"
              height="360"
              row-key="sectionNo"
              highlight-current-row
              @row-click="onSelectSectionRow"
            >
              <el-table-column prop="sectionNo" label="章节号" width="84" />
              <el-table-column prop="sectionTitle" label="章节标题" min-width="170" show-overflow-tooltip />
              <el-table-column label="状态" width="106">
                <template #default="{ row }">
                  <el-tag :type="sectionStatusTagType(row.status)" effect="light">{{ row.status }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column label="字数" width="90">
                <template #default="{ row }">{{ safeNumber(row.wordCount) }}</template>
              </el-table-column>
              <el-table-column label="更新时间" min-width="156">
                <template #default="{ row }">{{ formatDateTimeSafe(row.updatedAt) }}</template>
              </el-table-column>
            </el-table>
          </AppCard>

          <AppCard class="detail-card">
            <div class="card-title-row">
              <div class="card-title">章节详情</div>
              <el-button
                text
                type="primary"
                :disabled="!activeTaskNo || !selectedSectionNo"
                :loading="sectionDetailLoading"
                @click="onReloadCurrentSection"
              >
                刷新
              </el-button>
            </div>

            <div v-if="!selectedSectionNo" class="detail-empty">
              <el-empty description="请选择一个章节查看内容与引用证据" :image-size="74" />
            </div>

            <el-skeleton v-else :loading="sectionDetailLoading" :rows="8" animated>
              <template #default>
                <div class="detail-head">
                  <h3>{{ sectionDetail?.sectionNo || '--' }} {{ sectionDetail?.sectionTitle || '--' }}</h3>
                  <el-tag :type="sectionStatusTagType(sectionDetail?.status)" effect="light">{{ sectionDetail?.status || '--' }}</el-tag>
                </div>
                <div class="detail-updated">更新时间：{{ formatDateTimeSafe(sectionDetail?.updatedAt) }}</div>

                <pre class="markdown-box">{{ sectionDetail?.contentMd || '--' }}</pre>

                <div class="reference-title">引用证据</div>
                <el-table :data="sectionDetail?.references || []" max-height="220" stripe>
                  <el-table-column prop="refName" label="来源文件" min-width="180" show-overflow-tooltip />
                  <el-table-column label="页码" width="74">
                    <template #default="{ row }">{{ row.pageNo ?? '--' }}</template>
                  </el-table-column>
                  <el-table-column label="分值" width="94">
                    <template #default="{ row }">{{ formatScore(row.score) }}</template>
                  </el-table-column>
                  <el-table-column prop="quoteText" label="引用片段" min-width="250" show-overflow-tooltip />
                </el-table>
              </template>
            </el-skeleton>
          </AppCard>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue';
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus';
import { RefreshRight } from '@element-plus/icons-vue';
import { useRoute, useRouter } from 'vue-router';
import type {
  FileRecordVo,
  StandardAuthoringAgentTraceItem,
  StandardAuthoringCreateTaskRequest,
  StandardAuthoringExportRecord,
  StandardAuthoringSectionAggregate,
  StandardAuthoringSectionDetail,
  StandardAuthoringSectionSummary,
  StandardAuthoringTaskDetail,
  StandardAuthoringTaskStatus
} from '@/api/contracts';
import { fileApi } from '@/api/modules/file-api';
import { standardAuthoringApi, type StandardAuthoringTaskStreamRuntime } from '@/api/modules/standard-authoring-api';
import { formatDateTime } from '@/utils/format-date';
import {
  loadStandardAuthoringTaskHistory,
  saveStandardAuthoringTaskHistory
} from '@/utils/standard-authoring-task-history';

const TASK_HISTORY_MAX = 30;
const RECENT_TASKS_DISPLAY_MAX = 8;
const EXPORT_POLL_INTERVAL = 2500;
const AGENT_LOGO_COLORS = ['#2f6fed', '#0ea5a4', '#f59e0b', '#10b981', '#ef4444', '#8b5cf6', '#1f7a8c', '#2563eb'];
const AGENT_NAME_MAP_BY_KEY: Record<string, string> = {
  plan_agent: '规划智能体',
  section_parallel_agent: '章节并行调度智能体',
  review_agent: '校对智能体',
  compose_agent: '编排智能体',
  export_agent: '导出智能体'
};
const AGENT_NAME_MAP_BY_NAME: Record<string, string> = {
  PlanAgent: '规划智能体',
  SectionParallelAgent: '章节并行调度智能体',
  ReviewAgent: '校对智能体',
  ComposeAgent: '编排智能体',
  ExportAgent: '导出智能体',
  APPENDIXAgent: '附录章节智能体',
  SCOPEAgent: '范围章节智能体',
  TERMSAgent: '术语和定义章节智能体',
  NORMATIVE_REFERENCESAgent: '规范性引用文件章节智能体',
  TECHNICAL_REQUIREMENTSAgent: '技术要求章节智能体',
  MARK_PACKAGE_STORAGEAgent: '标志包装运输贮存章节智能体',
  INSPECTION_RULEAgent: '检验规则章节智能体',
  TEST_METHODAgent: '试验方法章节智能体'
};
const TASK_STEPS: Array<Extract<StandardAuthoringTaskStatus, 'PENDING' | 'PLANNING' | 'WRITING' | 'REVIEWING' | 'COMPOSING' | 'EXPORTING' | 'SUCCESS'>> =
  ['PENDING', 'PLANNING', 'WRITING', 'REVIEWING', 'COMPOSING', 'EXPORTING', 'SUCCESS'];

interface CreateFormState {
  topic: string;
  industry: string;
  standardType: string;
  mode: 'AUTO' | 'MANUAL';
  conversationId?: number;
  fileIds: number[];
  autoExportWord: boolean;
}

interface AgentThinkingPayload {
  stage?: string;
  objective?: string;
  strategy?: string;
  decision?: string;
  resultPreview?: string;
}

interface TraceDisplayItem extends StandardAuthoringAgentTraceItem {
  parsedThinking: AgentThinkingPayload | null;
  sortTimeMs: number;
}

interface TraceGroupItem {
  agentId: string;
  agentKey: string;
  agentName: string;
  logoText: string;
  logoColor: string;
  latestStatus: string;
  latestAt: string | null;
  traces: TraceDisplayItem[];
  workflowTraces: TraceDisplayItem[];
}

const formRef = ref<FormInstance>();
const route = useRoute();
const router = useRouter();
const creatingTask = ref(false);
const workspaceLoading = ref(false);
const sectionsLoading = ref(false);
const sectionDetailLoading = ref(false);
const tracesLoading = ref(false);
const exportingLoading = ref(false);
const triggeringExport = ref(false);
const cancelingTask = ref(false);

const streamConnecting = ref(false);
const streamConnected = ref(false);
const streamErrorMessage = ref('');

const fileOptionsLoading = ref(false);
const fileOptions = ref<FileRecordVo[]>([]);

const recentTaskNos = ref<string[]>([]);

const activeTaskNo = ref('');
const taskDetail = ref<StandardAuthoringTaskDetail | null>(null);
const sectionAggregate = reactive<StandardAuthoringSectionAggregate>({
  taskNo: '',
  total: 0,
  success: 0,
  running: 0,
  failed: 0,
  pending: 0
});
const sections = ref<StandardAuthoringSectionSummary[]>([]);
const selectedSectionNo = ref('');
const sectionDetail = ref<StandardAuthoringSectionDetail | null>(null);
const agentTraces = ref<StandardAuthoringAgentTraceItem[]>([]);
const focusedAgentId = ref('');
const focusedTraceId = ref<number | null>(null);
const exportRecord = ref<StandardAuthoringExportRecord | null>(null);

const createForm = reactive<CreateFormState>({
  topic: '',
  industry: '',
  standardType: '推荐性国家标准',
  mode: 'AUTO',
  conversationId: undefined,
  fileIds: [],
  autoExportWord: true
});

const formRules: FormRules = {
  topic: [{ required: true, message: '请输入标准主题', trigger: 'blur' }],
  industry: [{ required: true, message: '请输入行业', trigger: 'blur' }],
  standardType: [{ required: true, message: '请输入标准类型', trigger: 'blur' }]
};

let streamRuntime: StandardAuthoringTaskStreamRuntime | null = null;
let exportPollTimer: number | null = null;
const terminalSyncing = ref(false);

const hasActiveTask = computed(() => Boolean(activeTaskNo.value));
const canCancelTask = computed(() => hasActiveTask.value && !isTaskTerminal(taskDetail.value?.status));
const canTriggerExport = computed(() => {
  if (!hasActiveTask.value || !taskDetail.value) {
    return false;
  }
  return !['PENDING', 'PLANNING', 'WRITING', 'CANCELED'].includes(taskDetail.value.status);
});
const canDownloadExport = computed(
  () => exportRecord.value?.status === 'SUCCESS' && typeof exportRecord.value.ossUrl === 'string' && Boolean(exportRecord.value.ossUrl)
);
const streamStatusText = computed(() => {
  if (streamConnecting.value) {
    return '进度流连接中';
  }
  if (streamConnected.value) {
    return '进度流已连接';
  }
  if (streamErrorMessage.value) {
    return '进度流异常';
  }
  return '进度流未连接';
});
const streamStatusTagType = computed<'success' | 'warning' | 'danger' | 'info'>(() => {
  if (streamConnecting.value) {
    return 'warning';
  }
  if (streamConnected.value) {
    return 'success';
  }
  if (streamErrorMessage.value) {
    return 'danger';
  }
  return 'info';
});
const stepActive = computed(() => resolveStepActive(taskDetail.value?.status));
const stepProcessStatus = computed<'process' | 'error'>(() => {
  const status = taskDetail.value?.status || '';
  return status === 'FAILED' || status === 'CANCELED' ? 'error' : 'process';
});
const agentGroups = computed<TraceGroupItem[]>(() => {
  const grouped = new Map<string, { agentKey: string; agentName: string; traces: TraceDisplayItem[] }>();

  for (const trace of agentTraces.value) {
    const agentId = resolveAgentId(trace);
    const displayName = resolveAgentDisplayName(trace.agentKey, trace.agentName);
    const current = grouped.get(agentId);
    if (!current) {
      grouped.set(agentId, {
        agentKey: trace.agentKey || 'agent',
        agentName: displayName,
        traces: [normalizeTraceForDisplay(trace)]
      });
      continue;
    }
    if (!current.agentName) {
      current.agentName = displayName;
    }
    current.traces.push(normalizeTraceForDisplay(trace));
  }

  const groups = Array.from(grouped.entries()).map(([agentId, item]) => {
    const tracesByLatest = [...item.traces].sort((a, b) => b.sortTimeMs - a.sortTimeMs);
    const workflowTraces = [...item.traces].sort((a, b) => a.sortTimeMs - b.sortTimeMs);
    const latest = tracesByLatest[0];

    return {
      agentId,
      agentKey: item.agentKey,
      agentName: item.agentName,
      logoText: buildAgentLogoText(item.agentName, item.agentKey),
      logoColor: buildAgentLogoColor(item.agentKey),
      latestStatus: latest?.status || 'PENDING',
      latestAt: latest?.startedAt || latest?.updatedAt || latest?.finishedAt || null,
      traces: tracesByLatest,
      workflowTraces
    };
  });

  return groups.sort((a, b) => {
    const orderA = resolveAgentOrder(a.agentKey, a.agentName);
    const orderB = resolveAgentOrder(b.agentKey, b.agentName);
    if (orderA !== orderB) {
      return orderA - orderB;
    }
    const timeA = a.traces[0]?.sortTimeMs || 0;
    const timeB = b.traces[0]?.sortTimeMs || 0;
    return timeB - timeA;
  });
});
const focusedAgent = computed<TraceGroupItem | null>(() => {
  if (agentGroups.value.length === 0) {
    return null;
  }
  return agentGroups.value.find((item) => item.agentId === focusedAgentId.value) || agentGroups.value[0];
});
const focusedTrace = computed<TraceDisplayItem | null>(() => {
  const agent = focusedAgent.value;
  if (!agent || agent.workflowTraces.length === 0) {
    return null;
  }
  if (focusedTraceId.value !== null) {
    const matched = agent.workflowTraces.find((item) => item.id === focusedTraceId.value);
    if (matched) {
      return matched;
    }
  }
  return agent.workflowTraces[agent.workflowTraces.length - 1] || null;
});
const focusedTraceIndex = computed(() => {
  const agent = focusedAgent.value;
  const trace = focusedTrace.value;
  if (!agent || !trace) {
    return 0;
  }
  const index = agent.workflowTraces.findIndex((item) => item.id === trace.id);
  return index >= 0 ? index : 0;
});

watch(
  agentGroups,
  (groups) => {
    if (groups.length === 0) {
      focusedAgentId.value = '';
      focusedTraceId.value = null;
      return;
    }

    const exists = groups.some((item) => item.agentId === focusedAgentId.value);
    if (!focusedAgentId.value || !exists) {
      focusedAgentId.value = groups[0].agentId;
    }

    const activeAgent = groups.find((item) => item.agentId === focusedAgentId.value) || groups[0];
    const hasSelectedTrace = activeAgent.workflowTraces.some((item) => item.id === focusedTraceId.value);
    if (!hasSelectedTrace) {
      focusedTraceId.value = activeAgent.workflowTraces[activeAgent.workflowTraces.length - 1]?.id ?? null;
    }
  },
  { immediate: true }
);

onMounted(() => {
  recentTaskNos.value = loadStandardAuthoringTaskHistory(TASK_HISTORY_MAX).slice(0, RECENT_TASKS_DISPLAY_MAX);
  void fetchFileOptions();
  const taskNo = parseTaskNoFromQuery(route.query.taskNo);
  if (taskNo) {
    saveRecentTaskNo(taskNo);
    activeTaskNo.value = taskNo;
    void hydrateTaskWorkspace(taskNo, { openStream: true, resetSection: true }).catch(() => {
      ElMessage.error(`任务 ${taskNo} 加载失败，请稍后重试`);
    });
  }
});

onBeforeUnmount(() => {
  stopTaskStream();
  stopExportPolling();
});

function safeNumber(value: unknown): number {
  if (typeof value === 'number' && Number.isFinite(value)) {
    return value;
  }
  if (typeof value === 'string' && value.trim() && Number.isFinite(Number(value))) {
    return Number(value);
  }
  return 0;
}

function formatDateTimeSafe(value?: string | null): string {
  if (!value) {
    return '--';
  }
  return formatDateTime(value);
}

function formatCurrentNode(value?: string | null): string {
  if (!value) {
    return '--';
  }
  return resolveAgentDisplayName(undefined, value);
}

function formatFileSize(bytes?: number): string {
  const size = safeNumber(bytes);
  if (size <= 0) {
    return '--';
  }
  if (size >= 1024 * 1024) {
    return `${(size / (1024 * 1024)).toFixed(2)}MB`;
  }
  if (size >= 1024) {
    return `${(size / 1024).toFixed(2)}KB`;
  }
  return `${size}B`;
}

function formatDuration(durationMs?: number | null): string {
  const ms = safeNumber(durationMs);
  if (ms <= 0) {
    return '--';
  }
  if (ms < 1000) {
    return `${ms}ms`;
  }
  return `${(ms / 1000).toFixed(2)}s`;
}

function formatScore(score?: number): string {
  const normalized = safeNumber(score);
  if (normalized <= 0) {
    return '--';
  }
  return normalized.toFixed(4);
}

function normalizeTextField(value: unknown): string | undefined {
  if (typeof value !== 'string') {
    return undefined;
  }
  const normalized = value.trim();
  return normalized || undefined;
}

function parseThinkingJson(raw: string | null | undefined): AgentThinkingPayload | null {
  if (!raw || typeof raw !== 'string') {
    return null;
  }
  try {
    const parsed = JSON.parse(raw) as Record<string, unknown>;
    if (!parsed || typeof parsed !== 'object') {
      return null;
    }
    const thinking: AgentThinkingPayload = {
      stage: normalizeTextField(parsed.stage),
      objective: normalizeTextField(parsed.objective),
      strategy: normalizeTextField(parsed.strategy),
      decision: normalizeTextField(parsed.decision),
      resultPreview: normalizeTextField(parsed.resultPreview)
    };
    return Object.values(thinking).some((value) => Boolean(value)) ? thinking : null;
  } catch {
    return null;
  }
}

function resolveTraceSortTime(trace: StandardAuthoringAgentTraceItem): number {
  const raw = trace.startedAt || trace.updatedAt || trace.finishedAt;
  if (!raw) {
    return 0;
  }
  const timestamp = new Date(raw).getTime();
  return Number.isFinite(timestamp) ? timestamp : 0;
}

function resolveAgentId(trace: StandardAuthoringAgentTraceItem): string {
  const key = (trace.agentKey || '').trim();
  if (key) {
    return key;
  }
  const name = (trace.agentName || '').trim();
  if (name) {
    return name;
  }
  return `agent-${trace.id}`;
}

function resolveAgentDisplayName(agentKeyRaw?: string | null, agentNameRaw?: string | null): string {
  const agentKey = (agentKeyRaw || '').trim();
  const agentName = (agentNameRaw || '').trim();

  if (agentKey && AGENT_NAME_MAP_BY_KEY[agentKey]) {
    return AGENT_NAME_MAP_BY_KEY[agentKey];
  }
  if (agentName && AGENT_NAME_MAP_BY_NAME[agentName]) {
    return AGENT_NAME_MAP_BY_NAME[agentName];
  }

  if (agentKey.startsWith('section_agent_')) {
    return '章节写作智能体';
  }

  if (agentName.endsWith('Agent')) {
    return `${agentName.replace(/Agent$/, '')}智能体`;
  }

  if (agentName) {
    return agentName;
  }
  if (agentKey) {
    return agentKey;
  }
  return '智能体';
}

function normalizeTraceForDisplay(trace: StandardAuthoringAgentTraceItem): TraceDisplayItem {
  return {
    ...trace,
    parsedThinking: parseThinkingJson(trace.thinkingJson),
    sortTimeMs: resolveTraceSortTime(trace)
  };
}

function buildAgentLogoText(agentName: string, agentKey: string): string {
  const name = (agentName || '').trim();
  if (name) {
    return name.slice(0, 1).toUpperCase();
  }
  const key = (agentKey || '').trim();
  return key ? key.slice(0, 1).toUpperCase() : 'A';
}

function buildAgentLogoColor(agentKey: string): string {
  const key = (agentKey || '').trim();
  if (!key) {
    return AGENT_LOGO_COLORS[0];
  }
  let hash = 0;
  for (let i = 0; i < key.length; i += 1) {
    hash = (hash << 5) - hash + key.charCodeAt(i);
    hash |= 0;
  }
  const index = Math.abs(hash) % AGENT_LOGO_COLORS.length;
  return AGENT_LOGO_COLORS[index];
}

function resolveAgentOrder(agentKey: string, agentName: string): number {
  const value = `${agentKey} ${agentName}`.toLowerCase();
  if (value.includes('plan')) {
    return 10;
  }
  if (value.includes('section') || value.includes('write')) {
    return 20;
  }
  if (value.includes('review')) {
    return 30;
  }
  if (value.includes('compose')) {
    return 40;
  }
  if (value.includes('export')) {
    return 50;
  }
  return 90;
}

function resolveStepActive(status?: string): number {
  if (!status) {
    return 0;
  }
  if (status === 'FAILED' || status === 'CANCELED') {
    const current = taskDetail.value?.currentNode || '';
    if (current.includes('Plan')) {
      return 1;
    }
    if (current.includes('Section')) {
      return 2;
    }
    if (current.includes('Review')) {
      return 3;
    }
    if (current.includes('Compose')) {
      return 4;
    }
    if (current.includes('Export')) {
      return 5;
    }
    return 0;
  }
  const index = TASK_STEPS.findIndex((item) => item === status);
  return index >= 0 ? index : 0;
}

function isTaskTerminal(status?: string): boolean {
  return status === 'SUCCESS' || status === 'FAILED' || status === 'CANCELED';
}

function shouldPollExport(record: StandardAuthoringExportRecord | null): boolean {
  if (!record) {
    return false;
  }
  return record.status === 'PENDING' || record.status === 'RUNNING';
}

function taskStatusTagType(status?: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'SUCCESS') {
    return 'success';
  }
  if (status === 'FAILED' || status === 'CANCELED') {
    return 'danger';
  }
  if (status === 'WRITING' || status === 'REVIEWING' || status === 'COMPOSING' || status === 'EXPORTING' || status === 'PLANNING') {
    return 'warning';
  }
  return 'info';
}

function taskProgressBarStatus(status?: string): '' | 'success' | 'exception' | 'warning' {
  if (status === 'SUCCESS') {
    return 'success';
  }
  if (status === 'FAILED' || status === 'CANCELED') {
    return 'exception';
  }
  return '';
}

function sectionStatusTagType(status?: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'SUCCESS') {
    return 'success';
  }
  if (status === 'FAILED') {
    return 'danger';
  }
  if (status === 'RUNNING') {
    return 'warning';
  }
  return 'info';
}

function traceStatusTagType(status?: string): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'SUCCESS') {
    return 'success';
  }
  if (status === 'FAILED') {
    return 'danger';
  }
  if (status === 'RUNNING') {
    return 'warning';
  }
  return 'info';
}

function onFocusAgent(agentId: string): void {
  focusedAgentId.value = agentId;
  const agent = agentGroups.value.find((item) => item.agentId === agentId);
  focusedTraceId.value = agent?.workflowTraces[agent.workflowTraces.length - 1]?.id ?? null;
}

function onSelectAgentTrace(traceId: number): void {
  focusedTraceId.value = traceId;
}

function buildFileOptionLabel(file: FileRecordVo): string {
  return `${file.fileName} · ${formatFileSize(file.fileSize)} · ${file.parseStatusName || '解析成功'}`;
}

function parseTaskNoFromQuery(value: unknown): string {
  if (Array.isArray(value)) {
    return typeof value[0] === 'string' ? value[0].trim() : '';
  }
  return typeof value === 'string' ? value.trim() : '';
}

function saveRecentTaskNo(taskNo: string): void {
  const normalized = taskNo.trim();
  if (!normalized) {
    return;
  }
  const fullHistory = saveStandardAuthoringTaskHistory(normalized, TASK_HISTORY_MAX);
  recentTaskNos.value = fullHistory.slice(0, RECENT_TASKS_DISPLAY_MAX);
}

function syncRouteTaskNo(taskNo: string): void {
  const currentTaskNo = parseTaskNoFromQuery(route.query.taskNo);
  if (currentTaskNo === taskNo) {
    return;
  }
  void router.replace({
    path: route.path,
    query: {
      ...route.query,
      taskNo
    }
  });
}

function resetSectionAggregate(taskNo = ''): void {
  sectionAggregate.taskNo = taskNo;
  sectionAggregate.total = 0;
  sectionAggregate.success = 0;
  sectionAggregate.running = 0;
  sectionAggregate.failed = 0;
  sectionAggregate.pending = 0;
}

function rebuildSectionAggregateByList(): void {
  resetSectionAggregate(activeTaskNo.value);
  sectionAggregate.total = sections.value.length;
  for (const item of sections.value) {
    if (item.status === 'SUCCESS') {
      sectionAggregate.success += 1;
    } else if (item.status === 'RUNNING') {
      sectionAggregate.running += 1;
    } else if (item.status === 'FAILED') {
      sectionAggregate.failed += 1;
    } else {
      sectionAggregate.pending += 1;
    }
  }
}

function stopTaskStream(): void {
  if (streamRuntime) {
    streamRuntime.controller.abort();
    streamRuntime = null;
  }
  streamConnecting.value = false;
  streamConnected.value = false;
}

function stopExportPolling(): void {
  if (exportPollTimer !== null) {
    window.clearInterval(exportPollTimer);
    exportPollTimer = null;
  }
}

function startExportPolling(taskNo: string): void {
  stopExportPolling();
  exportPollTimer = window.setInterval(() => {
    if (exportingLoading.value) {
      return;
    }
    void pollExportUntilTerminal(taskNo);
  }, EXPORT_POLL_INTERVAL);
}

function sortTraces(list: StandardAuthoringAgentTraceItem[]): StandardAuthoringAgentTraceItem[] {
  const toTime = (item: StandardAuthoringAgentTraceItem): number => {
    const raw = item.startedAt || item.updatedAt || item.finishedAt;
    if (!raw) {
      return 0;
    }
    const time = new Date(raw).getTime();
    return Number.isFinite(time) ? time : 0;
  };
  return [...list].sort((a, b) => toTime(b) - toTime(a));
}

function upsertTrace(trace: StandardAuthoringAgentTraceItem): void {
  const index = agentTraces.value.findIndex((item) => item.id === trace.id);
  if (index >= 0) {
    agentTraces.value[index] = trace;
  } else {
    agentTraces.value.unshift(trace);
  }
  agentTraces.value = sortTraces(agentTraces.value);
}

function mergeTaskProgress(payload: StandardAuthoringTaskDetail): void {
  if (!taskDetail.value || taskDetail.value.taskNo !== payload.taskNo) {
    taskDetail.value = { ...payload };
    return;
  }
  taskDetail.value = {
    ...taskDetail.value,
    ...payload
  };
}

async function fetchFileOptions(keyword = ''): Promise<void> {
  fileOptionsLoading.value = true;
  try {
    const response = await fileApi.page({
      pageNo: 1,
      pageSize: 100,
      keyword: keyword.trim() || undefined
    });
    fileOptions.value = (response.records || []).filter((item) => item.parseStatus === 2);
  } finally {
    fileOptionsLoading.value = false;
  }
}

function onSearchFileOptions(keyword: string): void {
  void fetchFileOptions(keyword);
}

function onFocusFileSelector(): void {
  if (fileOptions.value.length === 0) {
    void fetchFileOptions();
  }
}

async function loadTaskDetail(taskNo: string): Promise<void> {
  taskDetail.value = await standardAuthoringApi.getTask(taskNo);
}

async function loadSections(taskNo: string): Promise<void> {
  sectionsLoading.value = true;
  try {
    sections.value = await standardAuthoringApi.listSections(taskNo);
    rebuildSectionAggregateByList();
  } finally {
    sectionsLoading.value = false;
  }
}

async function loadSectionDetail(taskNo: string, sectionNo: string): Promise<void> {
  if (!sectionNo) {
    sectionDetail.value = null;
    return;
  }
  sectionDetailLoading.value = true;
  try {
    sectionDetail.value = await standardAuthoringApi.getSectionDetail(taskNo, sectionNo);
  } finally {
    sectionDetailLoading.value = false;
  }
}

async function loadAgentTraces(taskNo: string): Promise<void> {
  tracesLoading.value = true;
  try {
    const list = await standardAuthoringApi.listAgentTraces(taskNo);
    agentTraces.value = sortTraces(list || []);
  } finally {
    tracesLoading.value = false;
  }
}

async function loadExportRecord(taskNo: string): Promise<void> {
  exportingLoading.value = true;
  try {
    exportRecord.value = await standardAuthoringApi.getExport(taskNo);
  } finally {
    exportingLoading.value = false;
  }
}

async function pollExportUntilTerminal(taskNo: string): Promise<void> {
  await loadExportRecord(taskNo);
  if (!shouldPollExport(exportRecord.value)) {
    stopExportPolling();
  }
}

async function syncTerminalState(taskNo: string): Promise<void> {
  if (terminalSyncing.value) {
    return;
  }
  terminalSyncing.value = true;
  try {
    await Promise.all([loadTaskDetail(taskNo), loadSections(taskNo), loadAgentTraces(taskNo), loadExportRecord(taskNo)]);
  } finally {
    terminalSyncing.value = false;
  }
}

function startTaskStream(taskNo: string): void {
  stopTaskStream();
  streamErrorMessage.value = '';
  streamConnecting.value = true;

  const runtime = standardAuthoringApi.subscribeTaskStream(taskNo, {
    onOpen: () => {
      streamConnecting.value = false;
      streamConnected.value = true;
    },
    onProgress: (payload) => {
      mergeTaskProgress(payload);
      if (isTaskTerminal(payload.status)) {
        stopTaskStream();
        void syncTerminalState(taskNo);
      }
    },
    onSection: (payload) => {
      sectionAggregate.taskNo = payload.taskNo;
      sectionAggregate.total = safeNumber(payload.total);
      sectionAggregate.success = safeNumber(payload.success);
      sectionAggregate.running = safeNumber(payload.running);
      sectionAggregate.failed = safeNumber(payload.failed);
      sectionAggregate.pending = safeNumber(payload.pending);
    },
    onAgentTrace: (trace) => {
      upsertTrace(trace);
    },
    onEnd: (payload) => {
      if (taskDetail.value) {
        taskDetail.value.status = payload.status;
      }
      stopTaskStream();
      void syncTerminalState(taskNo);
    },
    onError: (message) => {
      streamErrorMessage.value = message;
    }
  });

  streamRuntime = runtime;
  runtime.done
    .catch((error) => {
      if (error instanceof DOMException && error.name === 'AbortError') {
        return;
      }
      const message = error instanceof Error ? error.message : '进度流连接失败';
      streamErrorMessage.value = message;
    })
    .finally(() => {
      if (streamRuntime === runtime) {
        streamRuntime = null;
      }
      streamConnecting.value = false;
      streamConnected.value = false;
    });
}

async function hydrateTaskWorkspace(taskNo: string, options: { openStream?: boolean; resetSection?: boolean } = {}): Promise<void> {
  workspaceLoading.value = true;
  try {
    await Promise.all([loadTaskDetail(taskNo), loadSections(taskNo), loadAgentTraces(taskNo), loadExportRecord(taskNo)]);

    const hasCurrentSection = Boolean(selectedSectionNo.value) && sections.value.some((item) => item.sectionNo === selectedSectionNo.value);
    if (options.resetSection || !hasCurrentSection) {
      selectedSectionNo.value = sections.value[0]?.sectionNo || '';
    }

    if (selectedSectionNo.value) {
      await loadSectionDetail(taskNo, selectedSectionNo.value);
    } else {
      sectionDetail.value = null;
    }

    if (shouldPollExport(exportRecord.value)) {
      startExportPolling(taskNo);
    } else {
      stopExportPolling();
    }

    if (options.openStream !== false && taskDetail.value && !isTaskTerminal(taskDetail.value.status)) {
      startTaskStream(taskNo);
    } else {
      stopTaskStream();
    }
  } finally {
    workspaceLoading.value = false;
  }
}

async function onCreateTask(): Promise<void> {
  const formInstance = formRef.value;
  if (!formInstance || creatingTask.value) {
    return;
  }
  const valid = await formInstance.validate().catch(() => false);
  if (!valid) {
    return;
  }

  const conversationIdRaw = createForm.conversationId;
  const conversationId =
    typeof conversationIdRaw === 'number' && Number.isFinite(conversationIdRaw) && conversationIdRaw > 0 ? conversationIdRaw : undefined;
  const fileIds = Array.from(new Set(createForm.fileIds.filter((item) => Number.isFinite(item) && item > 0)));

  const payload: StandardAuthoringCreateTaskRequest = {
    topic: createForm.topic.trim(),
    industry: createForm.industry.trim(),
    standardType: createForm.standardType.trim(),
    mode: createForm.mode,
    autoExportWord: createForm.autoExportWord,
    conversationId,
    fileIds: fileIds.length > 0 ? fileIds : undefined
  };

  creatingTask.value = true;
  try {
    const created = await standardAuthoringApi.createTask(payload);
    activeTaskNo.value = created.taskNo;
    saveRecentTaskNo(created.taskNo);
    syncRouteTaskNo(created.taskNo);
    ElMessage.success(`任务已创建：${created.taskNo}`);
    await hydrateTaskWorkspace(created.taskNo, { openStream: true, resetSection: true });
  } finally {
    creatingTask.value = false;
  }
}

async function onOpenRecentTask(taskNo: string): Promise<void> {
  const normalized = taskNo.trim();
  if (!normalized || workspaceLoading.value) {
    return;
  }
  activeTaskNo.value = normalized;
  saveRecentTaskNo(normalized);
  syncRouteTaskNo(normalized);
  await hydrateTaskWorkspace(normalized, { openStream: true, resetSection: false });
}

function onGoTaskList(): void {
  void router.push('/standards/authoring/tasks');
}

async function onRefreshWorkspace(): Promise<void> {
  if (!activeTaskNo.value) {
    return;
  }
  await hydrateTaskWorkspace(activeTaskNo.value, { openStream: true, resetSection: false });
}

async function onReloadSections(): Promise<void> {
  if (!activeTaskNo.value) {
    return;
  }
  await loadSections(activeTaskNo.value);
}

async function onReloadCurrentSection(): Promise<void> {
  if (!activeTaskNo.value || !selectedSectionNo.value) {
    return;
  }
  await loadSectionDetail(activeTaskNo.value, selectedSectionNo.value);
}

function onSelectSectionRow(row: StandardAuthoringSectionSummary): void {
  if (!activeTaskNo.value || !row.sectionNo) {
    return;
  }
  selectedSectionNo.value = row.sectionNo;
  void loadSectionDetail(activeTaskNo.value, row.sectionNo);
}

async function onReloadTraces(): Promise<void> {
  if (!activeTaskNo.value) {
    return;
  }
  await loadAgentTraces(activeTaskNo.value);
}

async function onTriggerExport(): Promise<void> {
  if (!activeTaskNo.value || triggeringExport.value) {
    return;
  }
  triggeringExport.value = true;
  try {
    exportRecord.value = await standardAuthoringApi.triggerExport(activeTaskNo.value);
    ElMessage.success('已提交导出任务');
    if (shouldPollExport(exportRecord.value)) {
      startExportPolling(activeTaskNo.value);
    }
  } finally {
    triggeringExport.value = false;
  }
}

function onDownloadExport(): void {
  if (!exportRecord.value?.ossUrl) {
    return;
  }
  window.open(exportRecord.value.ossUrl, '_blank', 'noopener,noreferrer');
}

async function onCancelTask(): Promise<void> {
  if (!activeTaskNo.value || cancelingTask.value || isTaskTerminal(taskDetail.value?.status)) {
    return;
  }

  await ElMessageBox.confirm('确认取消当前标准编写任务？已完成章节不会自动回滚。', '取消任务确认', {
    type: 'warning',
    confirmButtonText: '确认取消',
    cancelButtonText: '继续执行'
  });

  cancelingTask.value = true;
  try {
    await standardAuthoringApi.cancelTask(activeTaskNo.value);
    stopTaskStream();
    stopExportPolling();
    ElMessage.success('任务已取消');
    await syncTerminalState(activeTaskNo.value);
  } finally {
    cancelingTask.value = false;
  }
}
</script>

<style scoped lang="scss">
.page-wrap {
  display: grid;
  gap: 16px;
  min-width: 0;
  overflow-x: hidden;
  animation: authoring-page-enter 240ms ease;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  justify-content: flex-end;
}

.authoring-grid {
  display: grid;
  grid-template-columns: 360px minmax(0, 1fr);
  gap: 16px;
  min-height: calc(100vh - 190px);
}

.left-panel {
  align-self: start;
  position: sticky;
  top: 88px;
  max-height: calc(100vh - 116px);
  overflow: auto;
}

.panel-title {
  font-size: 16px;
  font-weight: 700;
  color: #1e3250;
}

.panel-title.minor {
  margin-top: 2px;
  font-size: 14px;
}

.recent-title-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.create-btn {
  width: 100%;
  margin-top: 6px;
}

.file-selector {
  width: 100%;
}

.recent-list {
  display: grid;
  gap: 8px;
}

.recent-item {
  min-height: 36px;
  border-radius: 10px;
  border: 1px solid rgba(24, 55, 101, 0.14);
  background: #f7faff;
  color: #2a4772;
  text-align: left;
  padding: 0 10px;
  cursor: pointer;
  font-family: 'SF Mono', 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}

.recent-item.active {
  border-color: rgba(47, 111, 237, 0.46);
  background: #edf4ff;
  box-shadow: 0 8px 16px rgba(47, 111, 237, 0.14);
}

.right-panel {
  display: grid;
  gap: 16px;
  min-width: 0;
}

.status-card {
  border: 1px solid rgba(23, 50, 94, 0.12);
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.96), rgba(245, 250, 255, 0.96));
}

.status-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.task-no {
  font-size: 15px;
  font-weight: 700;
  color: #1c365a;
}

.task-meta {
  margin-top: 4px;
  color: #617897;
  font-size: 13px;
}

.overview-grid {
  margin-top: 14px;
  display: grid;
  grid-template-columns: 1.2fr repeat(3, minmax(0, 1fr));
  gap: 10px;
}

.overview-item {
  border-radius: 12px;
  border: 1px solid rgba(28, 58, 102, 0.12);
  background: #ffffff;
  padding: 10px 12px;
  min-width: 0;
}

.overview-label {
  font-size: 12px;
  color: #7486a1;
}

.overview-value {
  margin-top: 6px;
  font-size: 14px;
  font-weight: 600;
  color: #1d3558;
}

.error-banner,
.stream-banner {
  margin-top: 10px;
  border-radius: 10px;
  padding: 8px 10px;
  font-size: 13px;
}

.error-banner {
  border: 1px solid rgba(219, 63, 85, 0.28);
  background: rgba(255, 238, 242, 0.92);
  color: #b8304a;
}

.stream-banner {
  border: 1px solid rgba(238, 156, 57, 0.25);
  background: rgba(255, 246, 232, 0.95);
  color: #b77316;
}

.section-summary {
  margin-top: 12px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.workspace-grid {
  display: grid;
  grid-template-columns: 420px minmax(0, 1fr);
  gap: 16px;
}

.card-title-row {
  margin-bottom: 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.card-title {
  font-size: 15px;
  font-weight: 700;
  color: #22395d;
}

.detail-empty,
.trace-empty {
  min-height: 190px;
  display: grid;
  place-items: center;
}

.detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.detail-head h3 {
  margin: 0;
  font-size: 16px;
  color: #1f3455;
}

.detail-updated {
  margin-top: 6px;
  font-size: 12px;
  color: #6d7f99;
}

.markdown-box {
  margin-top: 10px;
  border-radius: 12px;
  border: 1px solid rgba(30, 58, 103, 0.12);
  background: #f8fbff;
  padding: 12px;
  max-height: 290px;
  overflow: auto;
  white-space: pre-wrap;
  line-height: 1.6;
  font-size: 13px;
  color: #1f2f48;
}

.reference-title {
  margin: 12px 0 8px;
  font-size: 13px;
  font-weight: 600;
  color: #4f6486;
}

.workflow-stage {
  border: 1px solid rgba(27, 54, 97, 0.12);
  border-radius: 14px;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.96), rgba(244, 249, 255, 0.96));
  padding: 14px 16px 12px;
  min-height: 340px;
  min-width: 0;
  max-width: 100%;
  overflow: hidden;
}

.workflow-stage-header {
  margin-bottom: 10px;
}

.trace-actions {
  display: inline-flex;
  align-items: center;
  gap: 2px;
}

.agent-lane {
  display: flex;
  gap: 10px;
  width: 100%;
  max-width: 100%;
  overflow-x: auto;
  overflow-y: hidden;
  padding-bottom: 8px;
  padding-right: 2px;
  margin-bottom: 8px;
  scrollbar-gutter: stable both-edges;
  -webkit-overflow-scrolling: touch;
}

.agent-lane-card {
  width: 216px;
  min-width: 216px;
  flex: 0 0 216px;
  border-radius: 14px;
  border: 1px solid rgba(28, 57, 105, 0.14);
  background: linear-gradient(180deg, #ffffff, #f4f8ff);
  padding: 11px 12px;
  cursor: pointer;
  transition: transform 180ms ease, box-shadow 180ms ease, border-color 180ms ease;
}

.agent-lane-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 12px 24px rgba(31, 65, 117, 0.12);
}

.agent-lane-card.active {
  border-color: rgba(47, 111, 237, 0.42);
  box-shadow: 0 12px 24px rgba(47, 111, 237, 0.16);
}

.agent-card-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.agent-logo {
  --logo-color: #2f6fed;
  width: 38px;
  height: 38px;
  border-radius: 11px;
  display: grid;
  place-items: center;
  background: var(--logo-color);
  color: #ffffff;
  font-size: 15px;
  font-weight: 700;
  flex-shrink: 0;
  box-shadow: 0 8px 14px rgba(36, 76, 138, 0.28);
}

.agent-logo.small {
  width: 30px;
  height: 30px;
  border-radius: 9px;
  font-size: 13px;
}

.agent-card-meta {
  min-width: 0;
}

.agent-card-name {
  font-size: 14px;
  font-weight: 700;
  color: #1f3558;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.agent-card-sub {
  margin-top: 2px;
  color: #6d7f99;
  font-size: 12px;
}

.agent-card-foot {
  margin-top: 10px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.agent-card-time {
  color: #6880a2;
  font-size: 12px;
}

.agent-detail-panel {
  margin-top: 8px;
  border-top: 1px solid rgba(27, 54, 97, 0.1);
  padding-top: 12px;
}

.agent-detail-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.agent-detail-left {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.agent-collapse-meta {
  display: grid;
  gap: 2px;
  min-width: 0;
  flex: 1;
}

.agent-collapse-name {
  color: #1f3558;
  font-size: 14px;
  font-weight: 700;
}

.agent-collapse-sub {
  color: #6d7f99;
  font-size: 12px;
  display: inline-flex;
  gap: 10px;
  flex-wrap: wrap;
  overflow-wrap: anywhere;
}

.step-switcher {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 8px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.step-chip {
  min-height: 32px;
  padding: 0 12px;
  border-radius: 999px;
  border: 1px solid rgba(31, 67, 119, 0.18);
  background: #f8fbff;
  color: #2a4a79;
  cursor: pointer;
  font-size: 12px;
  font-weight: 600;
}

.step-chip.active {
  border-color: rgba(47, 111, 237, 0.42);
  background: #edf4ff;
  color: #1f4e9c;
}

.workflow-item {
  border-radius: 12px;
  border: 1px solid rgba(27, 54, 97, 0.11);
  background: rgba(250, 253, 255, 0.92);
  padding: 10px 12px;
  margin-top: 10px;
}

.workflow-item.focus {
  box-shadow: 0 10px 20px rgba(32, 70, 125, 0.1);
}

.workflow-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.workflow-step {
  color: #214173;
  font-size: 13px;
  font-weight: 700;
}

.workflow-tags {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.workflow-time {
  color: #6b81a2;
  font-size: 12px;
}

.workflow-section {
  margin-top: 8px;
  font-size: 12px;
  color: #4f6487;
}

.workflow-line {
  margin-top: 6px;
  font-size: 12px;
  color: #314d73;
  line-height: 1.55;
  overflow-wrap: anywhere;
  word-break: break-word;
}

.thinking-box {
  margin-top: 8px;
  border-radius: 10px;
  border: 1px solid rgba(40, 86, 152, 0.16);
  background: linear-gradient(180deg, rgba(239, 246, 255, 0.86), rgba(248, 252, 255, 0.92));
  padding: 9px 10px;
}

.thinking-title {
  font-size: 12px;
  color: #29558f;
  font-weight: 700;
}

.thinking-grid {
  margin-top: 7px;
  display: grid;
  gap: 8px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.thinking-item {
  border-radius: 8px;
  background: #ffffff;
  border: 1px solid rgba(29, 69, 127, 0.1);
  padding: 7px 8px;
}

.thinking-item span {
  font-size: 11px;
  color: #6d82a0;
  text-transform: uppercase;
}

.thinking-item p {
  margin: 4px 0 0;
  font-size: 12px;
  line-height: 1.55;
  color: #1f365a;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  word-break: break-word;
}

.trace-error {
  margin-top: 6px;
  font-size: 12px;
  color: #b7364a;
}

.empty-card {
  min-height: 220px;
  display: grid;
  place-items: center;
}

.empty-logo {
  width: 72px;
  height: 72px;
  border-radius: 20px;
  display: grid;
  place-items: center;
  background: linear-gradient(140deg, #2f6fed, #61a7ff);
  color: #ffffff;
  font-size: 26px;
  font-weight: 700;
  letter-spacing: 0.02em;
}

@keyframes authoring-page-enter {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 1360px) {
  .authoring-grid {
    grid-template-columns: 320px minmax(0, 1fr);
  }

  .workspace-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 1024px) {
  .authoring-grid {
    grid-template-columns: 1fr;
  }

  .left-panel {
    position: static;
    max-height: none;
  }

  .overview-grid {
    grid-template-columns: 1fr;
  }

  .thinking-grid {
    grid-template-columns: 1fr;
  }

  .agent-lane-card {
    width: 192px;
    min-width: 192px;
    flex: 0 0 192px;
  }
}
</style>
