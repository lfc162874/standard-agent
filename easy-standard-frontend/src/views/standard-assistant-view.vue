<template>
  <main class="standard-assistant-page">
    <AssistantSidebar
      :sessions="sessions"
      :active-session-id="activeSessionId"
      @create-session="createSession"
      @select-session="switchSession"
    />

    <AssistantConversation
      :model-options="modelOptions"
      :selected-model="selectedModel"
      :messages="activeSession?.messages ?? []"
      :loading="loading"
      :rag-enabled="ragEnabled"
      :user-display-name="displayName"
      :user-profile="authStore.user"
      @send-question="handleAskQuestion"
      @change-model="handleModelChange"
      @toggle-rag="toggleRagEnabled"
      @regenerate-answer="handleRegenerateAnswer"
      @logout="handleLogout"
    />
  </main>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { ElMessage } from 'element-plus';
import AssistantConversation from '@/components/assistant/assistant-conversation.vue';
import AssistantSidebar from '@/components/assistant/assistant-sidebar.vue';
import { chatApi } from '@/api/modules/chat-api';
import { conversationApi } from '@/api/modules/conversation-api';
import { useAuthStore } from '@/store/modules/auth';
import type { ConversationDetail, ConversationMessage, ConversationSummary, RagReferenceItem } from '@/api/contracts';
import type { AssistantMessage, AssistantModelOption, AssistantSession } from '@/types/assistant';

const router = useRouter();
const authStore = useAuthStore();
const loading = ref(false);
const modelOptions = ref<AssistantModelOption[]>([]);
const selectedModel = ref('');
const ragEnabled = ref(false);
const sessionFileIdsMap = ref<Record<string, number[]>>({});
let detailRequestSerial = 0;

const sessions = ref<AssistantSession[]>([]);

const activeSessionId = ref('');

const activeSession = computed(() => sessions.value.find((item) => item.id === activeSessionId.value));
const displayName = computed(() => authStore.displayName);
const TYPEWRITER_INTERVAL_MS = 22;

onMounted(() => {
  authStore.syncFromStorage();
  void initializeAssistantPage();
});

async function initializeAssistantPage(): Promise<void> {
  await loadModelOptions();
  await loadConversationList({
    autoCreateWhenEmpty: true,
    loadActiveDetail: true,
    silentError: false
  });
}

function generateId(prefix: string): string {
  return `${prefix}_${Date.now()}_${Math.random().toString(16).slice(2, 8)}`;
}

function normalizeDateTime(value: string | undefined): string {
  return value || new Date().toISOString();
}

function resolveAssistantRole(role: ConversationMessage['role']): 'user' | 'assistant' | null {
  if (role === 'user' || role === 'assistant') {
    return role;
  }
  return null;
}

function mapConversationMessages(messages: ConversationMessage[]): AssistantMessage[] {
  const result: AssistantMessage[] = [];
  for (const item of messages) {
    const role = resolveAssistantRole(item.role);
    if (!role) {
      continue;
    }

    result.push({
      id: String(item.id),
      role,
      content: item.content || '',
      createdAt: normalizeDateTime(item.createTime)
    });
  }

  return result;
}

function ensureSelectedModelExists(modelName: string | undefined): void {
  const normalized = modelName?.trim();
  if (!normalized) {
    return;
  }

  const existing =
    modelOptions.value.find((item) => item.value === normalized) ??
    modelOptions.value.find((item) => item.label.toLowerCase() === normalized.toLowerCase());

  if (existing) {
    selectedModel.value = existing.value;
    return;
  }

  modelOptions.value = [
    {
      value: normalized,
      label: normalized,
      vendor: '会话模型'
    },
    ...modelOptions.value
  ];
  selectedModel.value = normalized;
}

function applyConversationDetail(detail: ConversationDetail): void {
  const sessionId = String(detail.id);
  const mappedMessages = mapConversationMessages(detail.messages || []);
  const detailFileIds = normalizeFileIds((detail.files || []).map((item) => item.fileId));
  const existing = sessions.value.find((item) => item.id === sessionId);

  if (existing) {
    existing.title = detail.title || existing.title || '新会话';
    existing.updatedAt = normalizeDateTime(detail.updateTime);
    existing.messages = mappedMessages;
  } else {
    sessions.value = [
      {
        id: sessionId,
        title: detail.title || '新会话',
        updatedAt: normalizeDateTime(detail.updateTime),
        messages: mappedMessages
      },
      ...sessions.value
    ];
  }

  saveSessionFileIds(sessionId, detailFileIds);
  ensureSelectedModelExists(detail.modelName);
}

function replaceSessionsBySummaries(list: ConversationSummary[]): void {
  const previousMessages = new Map(sessions.value.map((item) => [item.id, item.messages]));

  sessions.value = list.map((item) => {
    const sessionId = String(item.id);
    return {
      id: sessionId,
      title: item.title || '新会话',
      updatedAt: normalizeDateTime(item.updateTime),
      messages: previousMessages.get(sessionId) ?? []
    };
  });
}

function findSession(sessionId: string): AssistantSession | undefined {
  return sessions.value.find((item) => item.id === sessionId);
}

function appendMessageToSession(sessionId: string, message: AssistantMessage): void {
  const session = findSession(sessionId);
  if (!session) {
    return;
  }

  session.messages.push(message);
  session.updatedAt = message.createdAt;

  if (message.role === 'user' && session.messages.filter((item) => item.role === 'user').length <= 1) {
    session.title = message.content.slice(0, 22) || session.title;
  }
}

function markSessionUpdated(sessionId: string, dateTime?: string): void {
  const session = findSession(sessionId);
  if (!session) {
    return;
  }

  session.updatedAt = normalizeDateTime(dateTime);
}

function normalizeFileIds(fileIds: number[] = []): number[] {
  return Array.from(
    new Set(
      (Array.isArray(fileIds) ? fileIds : [])
        .map((item) => Number(item))
        .filter((item) => Number.isFinite(item) && item > 0)
    )
  );
}

function getSessionFileIds(sessionId: string): number[] {
  return sessionFileIdsMap.value[sessionId] || [];
}

function saveSessionFileIds(sessionId: string, fileIds: number[]): void {
  sessionFileIdsMap.value = {
    ...sessionFileIdsMap.value,
    [sessionId]: fileIds
  };
}

async function resolveConversationFileIdsBeforeAsk(sessionId: string): Promise<number[]> {
  const conversationId = Number(sessionId);
  if (!Number.isFinite(conversationId) || conversationId <= 0) {
    return getSessionFileIds(sessionId);
  }

  try {
    const detail = await conversationApi.detail(conversationId);
    const fileIds = normalizeFileIds((detail.files || []).map((item) => item.fileId));
    saveSessionFileIds(sessionId, fileIds);
    return fileIds;
  } catch {
    return getSessionFileIds(sessionId);
  }
}

function parseReferenceId(sourceId: string, fallback: number): number {
  const parsed = Number(sourceId);
  if (Number.isFinite(parsed) && parsed > 0) {
    return parsed;
  }
  return fallback;
}

function buildReferenceTitle(item: RagReferenceItem, fallbackIndex: number): string {
  const titleParts = [item.standard?.trim() || `检索结果${fallbackIndex}`];
  if (item.clause?.trim()) {
    titleParts.push(`条款 ${item.clause.trim()}`);
  }
  if (item.sourceType?.trim()) {
    titleParts.push(item.sourceType.trim());
  }
  return titleParts.join(' · ');
}

function mapRagReferencesToAssistantReferences(references: RagReferenceItem[]): AssistantMessage['references'] {
  return references.map((item, index) => ({
    id: parseReferenceId(item.sourceId, index + 1),
    title: buildReferenceTitle(item, index + 1),
    content: item.text?.trim() || '未返回命中内容'
  }));
}

function wait(duration: number): Promise<void> {
  return new Promise((resolve) => {
    setTimeout(resolve, duration);
  });
}

async function loadModelOptions(): Promise<void> {
  try {
    await wait(260);

    const mockedOptions: AssistantModelOption[] = [
      { value: 'qwen3.5-plus', label: 'Qwen3.5-Plus', vendor: 'Alibaba Cloud' },
      { value: 'glm-4.5', label: 'GLM-4.5', vendor: 'Zhipu AI' },
      { value: 'deepseek-v3', label: 'DeepSeek-V3', vendor: 'DeepSeek' }
    ];

    modelOptions.value = mockedOptions;
    if (!selectedModel.value && mockedOptions.length > 0) {
      selectedModel.value = mockedOptions[0].value;
    }
  } catch {
    ElMessage.warning('模型列表加载失败，已使用默认模型');
    modelOptions.value = [];
    selectedModel.value = '';
  }
}

interface LoadConversationListOptions {
  preferredActiveId?: string;
  autoCreateWhenEmpty?: boolean;
  loadActiveDetail?: boolean;
  silentError?: boolean;
}

async function loadConversationList(options: LoadConversationListOptions = {}): Promise<void> {
  try {
    const summaryList = await conversationApi.list();
    replaceSessionsBySummaries(summaryList);

    if (sessions.value.length === 0) {
      activeSessionId.value = '';
      if (options.autoCreateWhenEmpty) {
        await createSession({ silent: true });
      }
      return;
    }

    const hasPreferred = Boolean(options.preferredActiveId && findSession(options.preferredActiveId));
    const hasCurrent = Boolean(activeSessionId.value && findSession(activeSessionId.value));
    const nextActiveId = hasPreferred
      ? (options.preferredActiveId as string)
      : hasCurrent
      ? activeSessionId.value
      : sessions.value[0]?.id;

    if (!nextActiveId) {
      return;
    }

    activeSessionId.value = nextActiveId;

    if (options.loadActiveDetail !== false) {
      await loadConversationDetail(nextActiveId, { silentError: true });
    }
  } catch (error) {
    if (!options.silentError) {
      const message = error instanceof Error ? error.message : '获取会话列表失败';
      ElMessage.error(message);
    }
  }
}

interface LoadConversationDetailOptions {
  silentError?: boolean;
}

async function loadConversationDetail(sessionId: string, options: LoadConversationDetailOptions = {}): Promise<void> {
  const conversationId = Number(sessionId);
  if (!Number.isFinite(conversationId)) {
    return;
  }

  const requestToken = ++detailRequestSerial;
  try {
    const detail = await conversationApi.detail(conversationId);
    if (requestToken !== detailRequestSerial) {
      return;
    }

    applyConversationDetail(detail);
  } catch (error) {
    if (!options.silentError) {
      const message = error instanceof Error ? error.message : '获取会话详情失败';
      ElMessage.error(message);
    }
  }
}

interface CreateSessionOptions {
  silent?: boolean;
}

async function createSession(options: CreateSessionOptions = {}): Promise<string | null> {
  try {
    const created = await conversationApi.create({
      modelName: selectedModel.value || undefined
    });
    const sessionId = String(created.id);

    ensureSelectedModelExists(created.modelName);

    if (!findSession(sessionId)) {
      sessions.value = [
        {
          id: sessionId,
          title: created.title || '新会话',
          updatedAt: normalizeDateTime(created.createTime),
          messages: []
        },
        ...sessions.value
      ];
    }

    activeSessionId.value = sessionId;

    await loadConversationList({
      preferredActiveId: sessionId,
      autoCreateWhenEmpty: false,
      loadActiveDetail: true,
      silentError: true
    });

    if (!options.silent) {
      ElMessage.success('已创建新会话');
    }

    return sessionId;
  } catch (error) {
    if (!options.silent) {
      const message = error instanceof Error ? error.message : '创建会话失败';
      ElMessage.error(message);
    }
    return null;
  }
}

async function ensureActiveConversationId(): Promise<string | null> {
  if (activeSessionId.value && findSession(activeSessionId.value)) {
    return activeSessionId.value;
  }

  if (sessions.value.length > 0) {
    const fallbackId = sessions.value[0]?.id ?? '';
    if (fallbackId) {
      activeSessionId.value = fallbackId;
      await loadConversationDetail(fallbackId, { silentError: true });
      return fallbackId;
    }
  }

  return createSession({ silent: true });
}

async function switchSession(sessionId: string): Promise<void> {
  activeSessionId.value = sessionId;
  await loadConversationDetail(sessionId, { silentError: true });
}

function handleModelChange(modelValue: string): void {
  selectedModel.value = modelValue;
  const model = modelOptions.value.find((item) => item.value === modelValue);
  if (model) {
    ElMessage.success(`已切换模型：${model.label}`);
  }
}

function toggleRagEnabled(): void {
  ragEnabled.value = !ragEnabled.value;
  ElMessage.success(ragEnabled.value ? '已开启 RAG 检索增强' : '已关闭 RAG 检索增强');
}

async function askQuestionInternal(
  question: string,
  appendUserMessage: boolean,
  useRag: boolean,
  fileIds: number[] = []
): Promise<void> {
  const normalizedQuestion = question.trim();
  if (!normalizedQuestion) {
    return;
  }
  if (normalizedQuestion.length > 4000) {
    ElMessage.warning('问题长度不能超过 4000 字符');
    return;
  }

  const targetSessionId = await ensureActiveConversationId();
  if (!targetSessionId) {
    ElMessage.error('当前无法创建会话，请稍后重试');
    return;
  }

  const normalizedCurrentFileIds = normalizeFileIds(fileIds);
  const backendConversationFileIds = await resolveConversationFileIdsBeforeAsk(targetSessionId);
  const normalizedFileIds = normalizeFileIds([...backendConversationFileIds, ...normalizedCurrentFileIds]);
  saveSessionFileIds(targetSessionId, normalizedFileIds);
  const hasUploadedFiles = normalizedFileIds.length > 0;

  if (appendUserMessage) {
    const now = new Date().toISOString();
    appendMessageToSession(targetSessionId, {
      id: generateId('msg'),
      role: 'user',
      content: normalizedQuestion,
      createdAt: now
    });
  }

  const assistantMessageId = generateId('msg');
  const assistantMessage: AssistantMessage = {
    id: assistantMessageId,
    role: 'assistant',
    content: '正在思考中...',
    createdAt: new Date().toISOString()
  };
  appendMessageToSession(targetSessionId, assistantMessage);
  let hasDeltaChunk = false;
  let streamFinished = false;
  let charQueue = '';
  let isTyping = false;
  let pendingSuffix = '';
  let shouldRefreshSession = false;
  let resolveDrain: (() => void) | null = null;
  const drained = new Promise<void>((resolve) => {
    resolveDrain = resolve;
  });
  let renderedContent = assistantMessage.content;

  function updateAssistantContent(nextContent: string): void {
    renderedContent = nextContent;

    const session = sessions.value.find((item) => item.id === targetSessionId);
    if (!session) {
      return;
    }

    const message = session.messages.find((item) => item.id === assistantMessageId);
    if (!message) {
      return;
    }

    message.content = nextContent;
    markSessionUpdated(targetSessionId);
  }

  function updateAssistantReferences(references: AssistantMessage['references']): void {
    const session = sessions.value.find((item) => item.id === targetSessionId);
    if (!session) {
      return;
    }

    const message = session.messages.find((item) => item.id === assistantMessageId);
    if (!message) {
      return;
    }

    message.references = references;
    markSessionUpdated(targetSessionId);
  }

  function finishTypingIfReady(): void {
    if (!streamFinished || isTyping || charQueue.length > 0) {
      return;
    }

    if (!hasDeltaChunk && renderedContent === '正在思考中...') {
      updateAssistantContent(pendingSuffix || '未获取到有效回答，请重试。');
      pendingSuffix = '';
    }

    if (pendingSuffix) {
      updateAssistantContent(
        renderedContent
          ? `${renderedContent}\n\n${pendingSuffix}`
          : pendingSuffix
      );
      pendingSuffix = '';
    }
    resolveDrain?.();
  }

  function typeNextChar(): void {
    if (charQueue.length === 0) {
      isTyping = false;
      finishTypingIfReady();
      return;
    }

    if (!hasDeltaChunk) {
      updateAssistantContent('');
      hasDeltaChunk = true;
    }

    updateAssistantContent(renderedContent + charQueue.slice(0, 1));
    charQueue = charQueue.slice(1);
    window.setTimeout(typeNextChar, TYPEWRITER_INTERVAL_MS);
  }

  function enqueueChunk(chunk: string): void {
    if (!chunk) {
      return;
    }

    charQueue += chunk;
    if (!isTyping) {
      isTyping = true;
      window.setTimeout(typeNextChar, TYPEWRITER_INTERVAL_MS);
    }
  }

  loading.value = true;

  try {
    const parsedConversationId = Number(targetSessionId);
    if (hasUploadedFiles) {
      await chatApi.agentQueryStream(
        {
          question: normalizedQuestion,
          mode: 'AUTO',
          fileIds: normalizedFileIds,
          conversationId: Number.isFinite(parsedConversationId) && parsedConversationId > 0 ? parsedConversationId : undefined,
          topK: 8
        },
        {
          onDelta: enqueueChunk,
          onReferences: (references) => {
            const mappedReferences = mapRagReferencesToAssistantReferences(references);
            if (mappedReferences.length > 0) {
              updateAssistantReferences(mappedReferences);
            }
          },
          onError: (message) => {
            pendingSuffix = `[多PDF流式输出中断：${message}]`;
          }
        }
      );
      shouldRefreshSession = true;
    } else if (useRag) {
      const ragRequestPayload = {
        question: normalizedQuestion,
        conversationId: Number.isFinite(parsedConversationId) && parsedConversationId > 0 ? parsedConversationId : undefined
      };

      await chatApi.ragAskStream(
        ragRequestPayload,
        {
          onDelta: enqueueChunk,
          onReferences: (references) => {
            const mappedReferences = mapRagReferencesToAssistantReferences(references);
            if (mappedReferences.length > 0) {
              updateAssistantReferences(mappedReferences);
            }
          },
          onError: (message) => {
            pendingSuffix = `[RAG流式输出中断：${message}]`;
          }
        }
      );
    } else {
      const response = await conversationApi.chat(Number(targetSessionId), {
        message: normalizedQuestion
      });

      ensureSelectedModelExists(response.modelName);
      markSessionUpdated(targetSessionId, response.updateTime);
      shouldRefreshSession = true;

      if (response.answer?.trim()) {
        enqueueChunk(response.answer);
      }
    }

    streamFinished = true;
    finishTypingIfReady();
  } catch (error) {
    const requestLabel = hasUploadedFiles ? '多PDF智能处理' : useRag ? 'RAG问答' : '智能问答';
    const streamLabel = hasUploadedFiles ? '多PDF流式输出中断' : useRag ? 'RAG流式输出中断' : '流式输出中断';
    const message = error instanceof Error ? error.message : `${requestLabel}请求失败`;
    streamFinished = true;

    if (hasDeltaChunk || charQueue.length > 0) {
      pendingSuffix = pendingSuffix || `[${streamLabel}：${message}]`;
    } else {
      pendingSuffix = `抱歉，本次${requestLabel}处理失败：${message}`;
    }
    finishTypingIfReady();
    ElMessage.error(`${requestLabel}失败：${message}`);
  } finally {
    streamFinished = true;
    finishTypingIfReady();
    await drained;
    if (shouldRefreshSession) {
      await loadConversationList({
        preferredActiveId: targetSessionId,
        autoCreateWhenEmpty: false,
        loadActiveDetail: true,
        silentError: true
      });
    }
    loading.value = false;
  }
}

async function handleAskQuestion(payload: { question: string; useRag: boolean; fileIds?: number[] }): Promise<void> {
  if (loading.value) {
    return;
  }

  await askQuestionInternal(payload.question, true, payload.useRag, payload.fileIds || []);
}

async function handleRegenerateAnswer(): Promise<void> {
  if (loading.value) {
    return;
  }

  const latestUserQuestion = [...(activeSession.value?.messages ?? [])].reverse().find((item) => item.role === 'user');
  if (!latestUserQuestion) {
    ElMessage.warning('当前会话还没有可重试的问题');
    return;
  }

  await askQuestionInternal(latestUserQuestion.content, false, ragEnabled.value, []);
}

async function handleLogout(): Promise<void> {
  try {
    await authStore.logout();
  } finally {
    await router.push({ name: 'auth_login' });
  }
}
</script>

<style scoped lang="scss">
.standard-assistant-page {
  height: 100vh;
  min-height: 100vh;
  display: grid;
  grid-template-columns: 286px minmax(0, 1fr);
  overflow: hidden;
}

@media (max-width: 1024px) {
  .standard-assistant-page {
    height: auto;
    grid-template-columns: 1fr;
    overflow: visible;
  }
}
</style>
