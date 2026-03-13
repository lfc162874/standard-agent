<template>
  <section class="assistant-conversation">
    <header class="top-bar">
      <el-dropdown trigger="click" @command="onSelectModel">
        <button class="model-switch" type="button" :disabled="modelOptions.length === 0">
          {{ currentModelLabel }}
          <el-icon class="switch-arrow"><ArrowDown /></el-icon>
        </button>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item
              v-for="model in modelOptions"
              :key="model.value"
              :command="model.value"
              :class="{ 'is-current': model.value === selectedModel }"
            >
              <div class="model-option-item">
                <span class="model-option-name">{{ model.label }}</span>
                <span class="model-option-vendor">{{ model.vendor }}</span>
              </div>
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>

      <div class="top-actions">
        <button
          class="icon-button"
          type="button"
          title="历史记录"
          aria-label="查看历史记录"
          @click="notifyPlaceholder('历史记录')"
        >
          <el-icon><AlarmClock /></el-icon>
        </button>
        <button
          class="icon-button"
          type="button"
          title="复制会话"
          aria-label="复制当前会话"
          @click="notifyPlaceholder('复制会话')"
        >
          <el-icon><CopyDocument /></el-icon>
        </button>

        <el-popover placement="bottom-end" :width="272" trigger="click">
          <template #reference>
            <button class="icon-button profile-button" type="button" title="个人信息" aria-label="查看个人信息">
              <el-icon><User /></el-icon>
            </button>
          </template>

          <div class="profile-panel">
            <div class="profile-header">
              <div class="avatar-circle">{{ profileInitial }}</div>
              <div class="profile-meta">
                <div class="profile-name">{{ profileName }}</div>
                <div class="profile-sub">{{ userProfile?.username || 'unknown' }}</div>
              </div>
            </div>

            <dl class="profile-list">
              <div>
                <dt>用户ID</dt>
                <dd>{{ userProfile?.id ?? '--' }}</dd>
              </div>
              <div>
                <dt>角色</dt>
                <dd>{{ userProfile?.roleCode ?? '--' }}</dd>
              </div>
            </dl>

            <el-button class="profile-logout" type="primary" plain @click="$emit('logout')">退出登录</el-button>
          </div>
        </el-popover>
      </div>
    </header>

    <div ref="scrollContainerRef" class="chat-scroll">
      <section v-if="messages.length === 0" class="empty-view">
        <div class="headline greeting-headline" :key="greetingText">
          <span class="greeting-icon-wrap">
            <el-icon><component :is="greetingIcon" /></el-icon>
          </span>
          <span class="greeting-text-wrap">
            <span
              v-for="(char, index) in greetingChars"
              :key="`greet-${index}-${char}`"
              class="greeting-char"
              :style="{ animationDelay: `${index * greetingStepMs}ms` }"
            >
              {{ char }}
            </span>
          </span>
        </div>

        <p class="subtitle greeting-subtitle" :key="subtitleText">
          <span
            v-for="(char, index) in subtitleChars"
            :key="`sub-${index}-${char}`"
            class="subtitle-char"
            :style="{ animationDelay: `${subtitleStartDelay + index * subtitleStepMs}ms` }"
          >
            {{ char }}
          </span>
        </p>

        <div class="landing-composer-box">
          <div v-if="uploadedPdf" class="pdf-upload-card" :class="{ 'is-uploading': isPdfUploading }">
            <div class="pdf-upload-rail" aria-hidden="true"></div>
            <div class="pdf-icon-badge">PDF</div>
            <div class="pdf-upload-meta">
              <div class="pdf-upload-name" :title="uploadedPdf.name">{{ uploadedPdf.name }}</div>
              <div v-if="isPdfUploading" class="pdf-upload-progress">
                <div class="pdf-progress-head">
                  <span>上传中</span>
                  <span>{{ uploadProgressPercent }}%</span>
                </div>
                <div
                  class="pdf-progress-track"
                  role="progressbar"
                  :aria-valuemin="0"
                  :aria-valuemax="100"
                  :aria-valuenow="uploadProgressPercent"
                >
                  <div class="pdf-progress-fill" :style="{ width: `${uploadProgressPercent}%` }"></div>
                </div>
              </div>
              <div v-else-if="isPdfUploadFailed" class="pdf-upload-status is-failed">上传失败，请重试</div>
              <div v-else class="pdf-upload-status is-done">PDF {{ uploadedPdf.readableSize }}</div>
            </div>
            <button class="pdf-remove-btn" type="button" aria-label="移除PDF文件" @click="clearUploadedPdf">
              <el-icon><Close /></el-icon>
            </button>
          </div>

          <textarea
            v-model="draft"
            class="landing-input"
            :disabled="loading"
            placeholder="请输入标准相关问题，例如：ISO9001和IATF16949有什么区别？"
            @keydown="onKeyDown"
            @paste="onPasteIntoInput"
          />

          <div class="landing-toolbar">
            <div class="landing-tool-list">
              <button
                v-for="item in quickTools"
                :key="item.key"
                class="landing-tool-chip"
                :class="[`tone-${item.tone}`, { 'is-selected': selectedQuickToolKey === item.key }]"
                type="button"
                @click="onSelectQuickTool(item.key, item.label)"
              >
                <el-icon><component :is="item.icon" /></el-icon>
                <span>{{ item.label }}</span>
              </button>
              <button
                class="landing-tool-chip"
                :class="['tone-rag', { 'is-active': ragEnabled }]"
                type="button"
                @click="toggleRagMode"
              >
                <el-icon><Connection /></el-icon>
                <span>RAG检索</span>
              </button>
            </div>

            <div class="landing-action-list">
              <button class="landing-icon-btn" type="button" aria-label="全屏模式" @click="notifyPlaceholder('全屏模式')">
                <el-icon><FullScreen /></el-icon>
              </button>
              <button class="landing-icon-btn" type="button" aria-label="联网模式" @click="notifyPlaceholder('联网模式')">
                <el-icon><Link /></el-icon>
              </button>
              <button class="landing-icon-btn" type="button" aria-label="上传PDF附件" @click="openPdfPicker">
                <el-icon><Paperclip /></el-icon>
              </button>
              <button
                class="landing-send-btn"
                type="button"
                :disabled="!canSend"
                aria-label="发送消息"
                @click="submitQuestion"
              >
                <el-icon><ArrowUpBold /></el-icon>
              </button>
            </div>
          </div>
        </div>

        <div class="landing-capability-list">
          <button
            v-for="item in capabilityEntries"
            :key="item.key"
            class="capability-item"
            type="button"
            @click="notifyPlaceholder(item.label)"
          >
            <span class="capability-icon" :class="item.tint">
              <el-icon><component :is="item.icon" /></el-icon>
            </span>
            <span>{{ item.label }}</span>
          </button>
        </div>
      </section>

      <ul v-else class="message-list">
        <li v-for="message in messages" :key="message.id" class="message-row" :class="`role-${message.role}`">
          <article v-if="message.role === 'assistant'" class="assistant-answer-card">
            <div class="assistant-answer-head">
              <div class="assistant-logo">EA</div>
              <div class="assistant-title-wrap">
                <span class="assistant-title">{{ currentModelLabel }}</span>
                <span class="assistant-tag">{{ currentModelVendor }}</span>
              </div>
            </div>

            <div class="assistant-answer-text" v-html="formatAssistantContent(message.content)"></div>

            <div v-if="message.references?.length" class="reference-panel">
              <div class="reference-title">引用条款</div>
              <ul>
                <li v-for="item in message.references" :key="item.id" class="reference-item">
                  <div class="ref-name">[{{ item.id }}] {{ item.title }}</div>
                  <div class="ref-body">{{ item.content }}</div>
                </li>
              </ul>
            </div>

            <div class="answer-action-row">
              <div class="answer-action-group">
                <button class="answer-action" type="button" @click="notifyPlaceholder('AI编辑')">
                  <el-icon><EditPen /></el-icon>
                  <span>AI编辑</span>
                </button>
                <button class="answer-action" type="button" @click="notifyPlaceholder('导出PDF')">
                  <el-icon><Document /></el-icon>
                  <span>导出PDF</span>
                </button>
                <button class="answer-action" type="button" @click="copyAnswer(message.content)">
                  <el-icon><CopyDocument /></el-icon>
                  <span>复制</span>
                </button>
                <button class="answer-action" type="button" @click="notifyPlaceholder('分享')">
                  <el-icon><Share /></el-icon>
                  <span>分享</span>
                </button>
                <button class="answer-action" type="button" @click="$emit('regenerate-answer')">
                  <el-icon><RefreshRight /></el-icon>
                  <span>重新回答</span>
                </button>
              </div>

              <div class="feedback-group">
                <button class="feedback-btn" type="button" @click="submitFeedback('有帮助')">有帮助</button>
                <button class="feedback-btn" type="button" @click="submitFeedback('需改进')">需改进</button>
              </div>
            </div>
          </article>

          <div v-else class="user-bubble">{{ message.content }}</div>
        </li>

        <li v-if="shouldShowLoadingCard" class="message-row role-assistant">
          <article class="assistant-answer-card loading-card">
            <div class="assistant-answer-head">
              <div class="assistant-logo">EA</div>
              <div class="assistant-title-wrap">
                <span class="assistant-title">{{ currentModelLabel }}</span>
                <span class="assistant-tag">{{ currentModelVendor }}</span>
              </div>
            </div>
            <div class="assistant-answer-text">正在思考中，请稍候...</div>
          </article>
        </li>
      </ul>
    </div>

    <footer v-if="messages.length > 0" class="composer-wrap">
      <div class="composer-box">
        <div v-if="uploadedPdf" class="pdf-upload-card" :class="{ 'is-uploading': isPdfUploading }">
          <div class="pdf-upload-rail" aria-hidden="true"></div>
          <div class="pdf-icon-badge">PDF</div>
          <div class="pdf-upload-meta">
            <div class="pdf-upload-name" :title="uploadedPdf.name">{{ uploadedPdf.name }}</div>
            <div v-if="isPdfUploading" class="pdf-upload-progress">
              <div class="pdf-progress-head">
                <span>上传中</span>
                <span>{{ uploadProgressPercent }}%</span>
              </div>
              <div
                class="pdf-progress-track"
                role="progressbar"
                :aria-valuemin="0"
                :aria-valuemax="100"
                :aria-valuenow="uploadProgressPercent"
              >
                <div class="pdf-progress-fill" :style="{ width: `${uploadProgressPercent}%` }"></div>
              </div>
            </div>
            <div v-else-if="isPdfUploadFailed" class="pdf-upload-status is-failed">上传失败，请重试</div>
            <div v-else class="pdf-upload-status is-done">PDF {{ uploadedPdf.readableSize }}</div>
          </div>
          <button class="pdf-remove-btn" type="button" aria-label="移除PDF文件" @click="clearUploadedPdf">
            <el-icon><Close /></el-icon>
          </button>
        </div>

        <textarea
          v-model="draft"
          class="prompt-input"
          :disabled="loading"
          placeholder="请输入你的标准问题，例如：ISO9001和IATF16949有什么区别？"
          @keydown="onKeyDown"
          @paste="onPasteIntoInput"
        />

        <div class="composer-footer">
          <div class="composer-left-group">
            <button class="composer-icon-btn" type="button" aria-label="上传PDF附件" @click="openPdfPicker">
              <el-icon><Paperclip /></el-icon>
            </button>

            <div class="tool-group">
              <button
                type="button"
                class="tool-chip tone-rag"
                :class="{ 'is-active': ragEnabled }"
                @click="toggleRagMode"
              >
                RAG检索
              </button>
              <button type="button" class="tool-chip tone-think" disabled>思考</button>
              <button type="button" class="tool-chip tone-network" disabled>联网</button>
              <button type="button" class="tool-chip tone-agent" disabled>Agent</button>
            </div>
          </div>

          <button type="button" class="send-button" :disabled="!canSend" @click="submitQuestion">发送</button>
        </div>
      </div>
    </footer>

    <input
      ref="pdfInputRef"
      class="pdf-file-input"
      type="file"
      accept=".pdf,application/pdf"
      @change="onSelectPdfFile"
    />
  </section>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { ElMessage } from 'element-plus';
import {
  AlarmClock,
  ArrowDown,
  ArrowUpBold,
  Close,
  Connection,
  CopyDocument,
  DataAnalysis,
  Document,
  EditPen,
  FullScreen,
  Grid,
  Guide,
  Link,
  Microphone,
  Monitor,
  Opportunity,
  Operation,
  Paperclip,
  Picture,
  RefreshRight,
  Share,
  Sunrise,
  Sunny,
  MoonNight,
  User,
  VideoPlay
} from '@element-plus/icons-vue';
import { fileApi } from '@/api/modules/file-api';
import type { FileUploadVo, UserProfileVo } from '@/api/contracts';
import type { AssistantMessage, AssistantModelOption } from '@/types/assistant';

interface UploadedPdfFile {
  name: string;
  size: number;
  readableSize: string;
  fileId?: number;
  parseStatus?: number;
  parseTaskNo?: string;
  uploadTime?: string;
}

type PdfUploadState = 'idle' | 'uploading' | 'done' | 'failed';

const props = defineProps<{
  modelOptions: AssistantModelOption[];
  selectedModel: string;
  messages: AssistantMessage[];
  loading: boolean;
  ragEnabled: boolean;
  userDisplayName: string;
  userProfile: UserProfileVo | null;
}>();

const emit = defineEmits<{
  'send-question': [payload: { question: string; useRag: boolean; fileIds?: number[] }];
  'change-model': [value: string];
  'toggle-rag': [];
  'regenerate-answer': [];
  logout: [];
}>();

const draft = ref('');
const scrollContainerRef = ref<HTMLElement>();
const pdfInputRef = ref<HTMLInputElement>();
const selectedQuickToolKey = ref('');
const uploadedPdf = ref<UploadedPdfFile | null>(null);
const pdfUploadState = ref<PdfUploadState>('idle');
const uploadProgress = ref(0);
const greetingStepMs = 52;
const subtitleStepMs = 34;
let uploadRequestSerial = 0;
const quickTools = [
  { key: 'assistant', label: '任务助理', icon: Opportunity, tone: 'assistant' },
  { key: 'think', label: '深度思考', icon: Connection, tone: 'think' },
  { key: 'research', label: '深度研究', icon: Guide, tone: 'research' },
  { key: 'code', label: '代码', icon: Monitor, tone: 'code' },
  { key: 'image', label: '图像', icon: Picture, tone: 'image' },
  { key: 'more', label: '更多', icon: Operation, tone: 'more' }
];
const capabilityEntries = [
  { key: 'audio', label: '录音', icon: Microphone, tint: 'is-aqua' },
  { key: 'ppt', label: 'PPT', icon: DataAnalysis, tint: 'is-violet' },
  { key: 'video', label: '音视频', icon: VideoPlay, tint: 'is-blue' },
  { key: 'doc', label: '文档', icon: Document, tint: 'is-cyan' },
  { key: 'discover', label: '发现', icon: Grid, tint: 'is-indigo' }
];

const displayUserName = computed(() => {
  return props.userDisplayName?.trim() || props.userProfile?.nickname || props.userProfile?.username || '朋友';
});

const greetingPrefix = computed(() => {
  const hour = new Date().getHours();
  if (hour < 11) {
    return '早上好';
  }
  if (hour < 14) {
    return '中午好';
  }
  if (hour < 19) {
    return '下午好';
  }
  return '晚上好';
});

const greetingIcon = computed(() => {
  const hour = new Date().getHours();
  if (hour < 11) {
    return Sunrise;
  }
  if (hour < 19) {
    return Sunny;
  }
  return MoonNight;
});

const greetingText = computed(() => `${greetingPrefix.value}，${displayUserName.value}`);
const subtitleText = computed(() => '欢迎使用Easy标准智能助手，开始标准问答');
const greetingChars = computed(() => Array.from(greetingText.value));
const subtitleChars = computed(() => Array.from(subtitleText.value));
const subtitleStartDelay = computed(() => greetingChars.value.length * greetingStepMs + 180);

const currentModelLabel = computed(() => {
  const current = props.modelOptions.find((item) => item.value === props.selectedModel);
  if (current?.label) {
    return current.label;
  }
  if (props.selectedModel) {
    return props.selectedModel.toUpperCase();
  }
  return '默认模型';
});

const currentModelVendor = computed(() => {
  const current = props.modelOptions.find((item) => item.value === props.selectedModel);
  return current?.vendor || 'Mock';
});

const canSend = computed(() => !props.loading && Boolean(draft.value.trim()));
const shouldShowLoadingCard = computed(() => {
  if (!props.loading) {
    return false;
  }

  const lastMessage = props.messages[props.messages.length - 1];
  return !lastMessage || lastMessage.role !== 'assistant';
});
const isPdfUploading = computed(() => pdfUploadState.value === 'uploading');
const isPdfUploadFailed = computed(() => pdfUploadState.value === 'failed');
const uploadProgressPercent = computed(() => Math.max(0, Math.min(100, Math.round(uploadProgress.value))));

const profileName = computed(() => {
  return props.userProfile?.nickname || props.userProfile?.username || props.userDisplayName || '未登录用户';
});

const profileInitial = computed(() => {
  const source = profileName.value.trim();
  return source ? source.slice(0, 1).toUpperCase() : 'U';
});

function formatPdfFileSize(bytes: number): string {
  if (bytes >= 1024 * 1024) {
    return `${(bytes / (1024 * 1024)).toFixed(2)}MB`;
  }
  return `${Math.max(1, Math.round(bytes / 1024))}KB`;
}

function isPdfFile(file: File): boolean {
  return file.type === 'application/pdf' || /\.pdf$/i.test(file.name || '');
}

function mapUploadResult(payload: FileUploadVo, fallbackFile: File): UploadedPdfFile {
  const fileName = payload.fileName?.trim() || fallbackFile.name || `上传文件_${Date.now()}.pdf`;
  const size = typeof payload.fileSize === 'number' && payload.fileSize > 0 ? payload.fileSize : fallbackFile.size;

  return {
    name: fileName,
    size,
    readableSize: formatPdfFileSize(size),
    fileId: payload.fileId,
    parseStatus: payload.parseStatus,
    parseTaskNo: payload.parseTaskNo,
    uploadTime: payload.uploadTime
  };
}

async function uploadPdfToServer(file: File): Promise<void> {
  const requestToken = ++uploadRequestSerial;
  const fallbackName = file.name?.trim() || `上传文件_${Date.now()}.pdf`;

  uploadedPdf.value = {
    name: fallbackName,
    size: file.size,
    readableSize: formatPdfFileSize(file.size)
  };
  pdfUploadState.value = 'uploading';
  uploadProgress.value = 0;

  try {
    const response = await fileApi.upload(file, (percent) => {
      if (requestToken !== uploadRequestSerial) {
        return;
      }
      uploadProgress.value = percent;
    });
    if (requestToken !== uploadRequestSerial) {
      return;
    }

    uploadedPdf.value = mapUploadResult(response, file);
    uploadProgress.value = 100;
    pdfUploadState.value = 'done';
    ElMessage.success('PDF上传成功');
  } catch {
    if (requestToken !== uploadRequestSerial) {
      return;
    }

    uploadProgress.value = 0;
    pdfUploadState.value = 'failed';
  }
}

function extractFileFromClipboard(data: DataTransfer): File | null {
  for (let index = 0; index < data.files.length; index += 1) {
    const file = data.files.item(index);
    if (file) {
      return file;
    }
  }

  for (let index = 0; index < data.items.length; index += 1) {
    const item = data.items[index];
    if (item.kind === 'file') {
      const file = item.getAsFile();
      if (file) {
        return file;
      }
    }
  }

  return null;
}

function openPdfPicker(): void {
  if (props.loading) {
    return;
  }
  if (isPdfUploading.value) {
    ElMessage.info('文件上传中，请稍候');
    return;
  }

  pdfInputRef.value?.click();
}

function onSelectPdfFile(event: Event): void {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';

  if (!file) {
    return;
  }

  if (!isPdfFile(file)) {
    ElMessage.warning('暂时仅支持上传 PDF 文件');
    return;
  }

  void uploadPdfToServer(file);
}

function onPasteIntoInput(event: ClipboardEvent): void {
  if (isPdfUploading.value) {
    return;
  }
  if (!event.clipboardData) {
    return;
  }

  const file = extractFileFromClipboard(event.clipboardData);
  if (!file) {
    return;
  }

  event.preventDefault();

  if (!isPdfFile(file)) {
    ElMessage.warning('粘贴文件仅支持 PDF');
    return;
  }

  void uploadPdfToServer(file);
}

function clearUploadedPdf(): void {
  uploadRequestSerial += 1;
  uploadedPdf.value = null;
  pdfUploadState.value = 'idle';
  uploadProgress.value = 0;
}

function submitQuestion(): void {
  const content = draft.value.trim();
  if (!content || props.loading) {
    return;
  }

  if (isPdfUploading.value) {
    ElMessage.info('文件上传中，请稍候再发送');
    return;
  }

  if (uploadedPdf.value && (pdfUploadState.value !== 'done' || !uploadedPdf.value.fileId)) {
    ElMessage.warning('PDF尚未上传成功，请重新上传后再发送');
    return;
  }

  const uploadedFileId = uploadedPdf.value?.fileId;
  const fileIds =
    typeof uploadedFileId === 'number' && Number.isFinite(uploadedFileId) && uploadedFileId > 0
      ? [uploadedFileId]
      : undefined;

  emit('send-question', { question: content, useRag: props.ragEnabled, fileIds });
  draft.value = '';
}

function onKeyDown(event: KeyboardEvent): void {
  if (event.key !== 'Enter' || event.shiftKey) {
    return;
  }

  event.preventDefault();
  submitQuestion();
}

function onSelectModel(command: string | number): void {
  emit('change-model', String(command));
}

function toggleRagMode(): void {
  emit('toggle-rag');
}

function onSelectQuickTool(key: string, label: string): void {
  selectedQuickToolKey.value = selectedQuickToolKey.value === key ? '' : key;
  notifyPlaceholder(label);
}

function notifyPlaceholder(label: string): void {
  ElMessage.info(`${label}功能将在后续开放`);
}

async function copyAnswer(content: string): Promise<void> {
  try {
    await navigator.clipboard.writeText(content);
    ElMessage.success('回答已复制');
  } catch {
    ElMessage.error('复制失败，请手动复制');
  }
}

function submitFeedback(type: string): void {
  ElMessage.success(`已记录反馈：${type}`);
}

function escapeHtml(raw: string): string {
  return raw
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function formatInlineMarkdown(line: string): string {
  return line
    .replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>')
    .replace(/__(.+?)__/g, '<strong>$1</strong>')
    .replace(/`([^`]+)`/g, '<code>$1</code>')
    .replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g, '<a href="$2" target="_blank" rel="noopener noreferrer">$1</a>');
}

function formatAssistantContent(raw: string): string {
  const safeText = escapeHtml(raw || '').replace(/\r\n/g, '\n');
  const lines = safeText.split('\n');
  let inUnorderedList = false;
  let html = '';

  for (const sourceLine of lines) {
    const line = sourceLine.trimEnd();
    const listMatch = line.match(/^\s*[*-]\s+(.+)$/);

    if (listMatch) {
      if (!inUnorderedList) {
        html += '<ul>';
        inUnorderedList = true;
      }
      html += `<li>${formatInlineMarkdown(listMatch[1])}</li>`;
      continue;
    }

    if (inUnorderedList) {
      html += '</ul>';
      inUnorderedList = false;
    }

    if (!line.trim()) {
      html += '<div class="md-gap"></div>';
      continue;
    }

    html += `<p>${formatInlineMarkdown(line)}</p>`;
  }

  if (inUnorderedList) {
    html += '</ul>';
  }

  return html || '<p></p>';
}

watch(
  () => [props.messages.length, props.loading, props.messages[props.messages.length - 1]?.content ?? ''],
  () => {
    nextTick(() => {
      if (scrollContainerRef.value) {
        scrollContainerRef.value.scrollTop = scrollContainerRef.value.scrollHeight;
      }
    });
  }
);

onBeforeUnmount(() => {
  uploadRequestSerial += 1;
});
</script>

<style scoped src="@/styles/assistant-conversation.scss" lang="scss"></style>
