<template>
  <aside class="assistant-sidebar">
    <div class="brand-section">
      <div class="brand-mark">EA</div>
      <div class="brand-copy">
        <h1>标准智能助手</h1>
        <p>Easy Standard Agent</p>
      </div>
    </div>

    <el-input v-model="searchKeyword" class="session-search" placeholder="搜索历史对话" clearable />

    <section class="agent-list">
      <div class="section-title">助手能力</div>
      <button class="agent-item" :class="{ active: isAssistantActive }" type="button" @click="goToAssistant">
        标准问答
      </button>
      <button class="agent-item" :class="{ active: isVectorActive }" type="button" @click="goToVectorMaintenance">
        向量数据维护
      </button>
      <button class="agent-item" :class="{ active: isFileMaintenanceActive }" type="button" @click="goToFileMaintenance">
        文件维护
      </button>
      <button class="agent-item" :class="{ active: isAuthoringActive }" type="button" @click="goToStandardAuthoring">
        标准编写
      </button>
      <button class="agent-item" :class="{ active: isAuthoringTaskListActive }" type="button" @click="goToStandardAuthoringTaskList">
        我的标准任务
      </button>
      <button class="agent-item" :class="{ active: isKafkaActive }" type="button" @click="goToKafkaMonitor">
        Kafka监控
      </button>
      <button class="agent-item" type="button" disabled>差异分析（即将开放）</button>
    </section>

    <section class="history-list">
      <div class="section-title history-header">
        <span>最近会话</span>
        <el-button text type="primary" @click="$emit('create-session')">新建</el-button>
      </div>

      <button
        v-for="session in filteredSessions"
        :key="session.id"
        type="button"
        class="history-item"
        :class="{ active: session.id === activeSessionId }"
        @click="$emit('select-session', session.id)"
      >
        <div class="title-line">{{ session.title }}</div>
        <div class="meta-line">{{ formatRelativeTime(session.updatedAt) }}</div>
      </button>

      <div v-if="filteredSessions.length === 0" class="empty-line">暂无匹配会话</div>
    </section>

    <el-button class="new-chat-button" type="primary" @click="$emit('create-session')">开始新对话</el-button>
  </aside>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import type { AssistantSession } from '@/types/assistant';

const props = defineProps<{
  sessions: AssistantSession[];
  activeSessionId: string;
}>();

const route = useRoute();
const router = useRouter();
const searchKeyword = ref('');
const isAssistantActive = computed(() => route.path === '/assistant');
const isVectorActive = computed(() => route.path.startsWith('/vector/maintenance'));
const isFileMaintenanceActive = computed(() => route.path.startsWith('/file/maintenance'));
const isAuthoringActive = computed(() => route.path === '/standards/authoring' || route.path.startsWith('/standards/draft'));
const isAuthoringTaskListActive = computed(() => route.path.startsWith('/standards/authoring/tasks'));
const isKafkaActive = computed(() => route.path.startsWith('/kafka/monitor'));

const filteredSessions = computed(() => {
  const keyword = searchKeyword.value.trim().toLowerCase();
  if (!keyword) {
    return props.sessions;
  }

  return props.sessions.filter((session) => session.title.toLowerCase().includes(keyword));
});

function formatRelativeTime(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return '--';
  }

  const now = Date.now();
  const diffMinutes = Math.floor((now - date.getTime()) / (1000 * 60));

  if (diffMinutes < 1) {
    return '刚刚';
  }
  if (diffMinutes < 60) {
    return `${diffMinutes} 分钟前`;
  }

  const diffHours = Math.floor(diffMinutes / 60);
  if (diffHours < 24) {
    return `${diffHours} 小时前`;
  }

  const diffDays = Math.floor(diffHours / 24);
  return `${diffDays} 天前`;
}

function goToAssistant(): void {
  if (isAssistantActive.value) {
    return;
  }
  void router.push('/assistant');
}

function goToVectorMaintenance(): void {
  if (isVectorActive.value) {
    return;
  }
  void router.push('/vector/maintenance');
}

function goToFileMaintenance(): void {
  if (isFileMaintenanceActive.value) {
    return;
  }
  void router.push('/file/maintenance');
}

function goToStandardAuthoring(): void {
  if (isAuthoringActive.value) {
    return;
  }
  void router.push('/standards/authoring');
}

function goToStandardAuthoringTaskList(): void {
  if (isAuthoringTaskListActive.value) {
    return;
  }
  void router.push('/standards/authoring/tasks');
}

function goToKafkaMonitor(): void {
  if (isKafkaActive.value) {
    return;
  }
  void router.push('/kafka/monitor');
}
</script>

<style scoped lang="scss">
.assistant-sidebar {
  width: 286px;
  min-width: 286px;
  height: 100%;
  min-height: 0;
  padding: 18px 14px 16px;
  display: grid;
  grid-template-rows: auto auto auto 1fr auto;
  gap: 14px;
  border-right: 1px solid rgba(16, 30, 50, 0.1);
  background: linear-gradient(180deg, #f5f8ff 0%, #eef4ff 100%);
  overflow: hidden;
}

.brand-section {
  display: flex;
  align-items: center;
  gap: 10px;
}

.brand-mark {
  width: 34px;
  height: 34px;
  border-radius: 50%;
  display: grid;
  place-items: center;
  color: #ffffff;
  font-weight: 700;
  background: linear-gradient(135deg, #2f6fed, #44a4ff);
  box-shadow: 0 8px 18px rgba(47, 111, 237, 0.35);
}

.brand-copy h1 {
  margin: 0;
  font-size: 20px;
  letter-spacing: 0.01em;
}

.brand-copy p {
  margin: 2px 0 0;
  font-size: 12px;
  color: #60708a;
}

.session-search {
  :deep(.el-input__wrapper) {
    border-radius: 12px;
    min-height: 42px;
  }
}

.section-title {
  font-size: 12px;
  color: #7a879c;
  letter-spacing: 0.03em;
}

.agent-list {
  display: grid;
  gap: 8px;
}

.agent-item {
  min-height: 42px;
  border: 1px solid rgba(28, 57, 105, 0.12);
  border-radius: 12px;
  text-align: left;
  padding: 0 12px;
  background: rgba(255, 255, 255, 0.86);
  color: #223453;
  font-weight: 600;
  cursor: pointer;
}

.agent-item.active {
  border-color: rgba(47, 111, 237, 0.42);
  box-shadow: 0 8px 14px rgba(47, 111, 237, 0.14);
}

.agent-item:disabled {
  opacity: 0.52;
  cursor: not-allowed;
}

.history-list {
  min-height: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
  overflow: auto;
  padding-right: 2px;
}

.history-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.history-item {
  border: 1px solid rgba(28, 57, 105, 0.12);
  border-radius: 12px;
  min-height: 62px;
  padding: 8px 10px;
  text-align: left;
  background: rgba(255, 255, 255, 0.88);
}

.history-item.active {
  border-color: rgba(47, 111, 237, 0.42);
  background: linear-gradient(180deg, #ffffff, #f3f8ff);
}

.title-line {
  font-size: 14px;
  font-weight: 600;
  color: #1e2f4c;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.meta-line {
  margin-top: 6px;
  font-size: 12px;
  color: #66768e;
}

.empty-line {
  font-size: 12px;
  color: #7a879c;
  padding: 8px 2px;
}

.new-chat-button {
  min-height: 44px;
  border-radius: 12px;
  font-weight: 700;
}

@media (max-width: 1024px) {
  .assistant-sidebar {
    width: 100%;
    min-width: 100%;
    height: auto;
    border-right: none;
    border-bottom: 1px solid rgba(16, 30, 50, 0.1);
    grid-template-rows: auto;
  }

  .history-list {
    max-height: 220px;
  }
}
</style>
