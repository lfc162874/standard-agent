<template>
  <div class="page-wrap">
    <AppPageHeader
      title="文件维护模块"
      description="覆盖上传、解析触发、重命名、删除、元数据查看、结构化内容分页查看等维护能力。上传与解析解耦，支持手动控制任务。"
    >
      <template #actions>
        <div class="header-actions">
          <el-button :loading="refreshing" @click="onRefreshList">
            <el-icon><RefreshRight /></el-icon>
            刷新
          </el-button>
          <el-button type="primary" :loading="uploading" @click="onOpenUploadPicker">
            <el-icon><UploadFilled /></el-icon>
            上传文件
          </el-button>
          <el-button
            type="danger"
            plain
            :disabled="selectedFileIds.length === 0"
            :loading="batchDeleting"
            @click="onBatchDelete"
          >
            批量删除（{{ selectedFileIds.length }}）
          </el-button>
        </div>
      </template>
    </AppPageHeader>

    <el-alert
      class="tip-alert"
      type="info"
      show-icon
      :closable="false"
      title="上传后不会自动解析。请在列表中手动点击“开始解析”，失败后可使用“重试解析”。"
    />

    <AppCard v-if="uploading" class="upload-card">
      <div class="upload-row">
        <div class="upload-name">正在上传：{{ uploadingFileName || '--' }}</div>
        <div class="upload-progress">{{ uploadProgress }}%</div>
      </div>
      <el-progress :percentage="uploadProgress" :stroke-width="12" striped striped-flow />
    </AppCard>

    <AppCard>
      <div class="toolbar-line">
        <el-input
          v-model="query.keyword"
          class="toolbar-search"
          clearable
          placeholder="按文件名搜索"
          @keyup.enter="onSearch"
          @clear="onSearch"
        />
        <div class="toolbar-actions">
          <el-button :loading="loadingList" @click="onSearch">
            <el-icon><Search /></el-icon>
            查询
          </el-button>
        </div>
      </div>

      <el-table
        ref="fileTableRef"
        v-loading="loadingList"
        :data="files"
        stripe
        row-key="fileId"
        @selection-change="onSelectionChange"
      >
        <el-table-column type="selection" width="48" />
        <el-table-column prop="fileName" label="文件名" min-width="220" show-overflow-tooltip />
        <el-table-column prop="fileType" label="类型" width="90" />
        <el-table-column label="大小" width="110">
          <template #default="{ row }">{{ formatFileSize(row.fileSize) }}</template>
        </el-table-column>
        <el-table-column label="解析状态" width="124">
          <template #default="{ row }">
            <el-tag :type="parseStatusTagType(row.parseStatus)" effect="light">
              {{ parseStatusText(row.parseStatus, row.parseStatusName) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="向量状态" width="124">
          <template #default="{ row }">
            <el-tag :type="vectorStatusTagType(row.vectorStatus)" effect="light">
              {{ vectorStatusText(row.vectorStatus, row.vectorStatusName) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="内容块/向量块" width="150">
          <template #default="{ row }">{{ safeNumber(row.contentBlockCount) }} / {{ safeNumber(row.vectorChunkCount) }}</template>
        </el-table-column>
        <el-table-column prop="parseTaskNo" label="任务号" min-width="190" show-overflow-tooltip />
        <el-table-column label="上传时间" min-width="168">
          <template #default="{ row }">{{ formatDateTimeSafe(row.uploadTime) }}</template>
        </el-table-column>
        <el-table-column label="解析完成" min-width="168">
          <template #default="{ row }">{{ formatDateTimeSafe(row.parsedAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="330" fixed="right">
          <template #default="{ row }">
            <div class="row-action-line">
              <el-button text type="primary" @click="onOpenDetail(row.fileId)">详情</el-button>
              <el-button
                text
                type="primary"
                :disabled="!canStartParse(row.parseStatus)"
                :loading="parseLoadingId === row.fileId"
                @click="onStartParse(row)"
              >
                开始解析
              </el-button>
              <el-button
                text
                type="warning"
                :disabled="!canRetryParse(row.parseStatus)"
                :loading="retryLoadingId === row.fileId"
                @click="onRetryParse(row)"
              >
                重试解析
              </el-button>
              <el-dropdown @command="(command) => onRowCommand(command, row)">
                <el-button text>
                  更多
                  <el-icon><ArrowDown /></el-icon>
                </el-button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="metadata">查看元数据</el-dropdown-item>
                    <el-dropdown-item command="contents">结构化内容</el-dropdown-item>
                    <el-dropdown-item command="rename">重命名</el-dropdown-item>
                    <el-dropdown-item command="delete" divided>删除文件</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrap">
        <el-pagination
          v-model:current-page="pagination.pageNo"
          v-model:page-size="pagination.pageSize"
          background
          layout="total, sizes, prev, pager, next, jumper"
          :page-sizes="[10, 20, 50, 100]"
          :total="pagination.total"
          @current-change="onPageChange"
          @size-change="onPageSizeChange"
        />
      </div>
    </AppCard>

    <el-drawer v-model="detailVisible" size="58%" destroy-on-close>
      <template #header>
        <div class="drawer-title">文件详情</div>
      </template>

      <el-skeleton :loading="detailLoading" :rows="8" animated>
        <template #default>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="文件ID">{{ detailData?.fileId ?? '--' }}</el-descriptions-item>
            <el-descriptions-item label="文件名">{{ detailData?.fileName || '--' }}</el-descriptions-item>
            <el-descriptions-item label="文件类型">{{ detailData?.fileType || '--' }}</el-descriptions-item>
            <el-descriptions-item label="大小">{{ formatFileSize(detailData?.fileSize) }}</el-descriptions-item>
            <el-descriptions-item label="解析状态">
              <el-tag :type="parseStatusTagType(detailData?.parseStatus)" effect="light">
                {{ parseStatusText(detailData?.parseStatus, detailData?.parseStatusName) }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="向量状态">
              <el-tag :type="vectorStatusTagType(detailData?.vectorStatus)" effect="light">
                {{ vectorStatusText(detailData?.vectorStatus, detailData?.vectorStatusName) }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="任务号">{{ detailData?.parseTaskNo || '--' }}</el-descriptions-item>
            <el-descriptions-item label="上传时间">{{ formatDateTimeSafe(detailData?.uploadTime) }}</el-descriptions-item>
            <el-descriptions-item label="解析完成">{{ formatDateTimeSafe(detailData?.parsedAt) }}</el-descriptions-item>
            <el-descriptions-item label="内容块/向量块">
              {{ safeNumber(detailData?.contentBlockCount) }} / {{ safeNumber(detailData?.vectorChunkCount) }}
            </el-descriptions-item>
          </el-descriptions>

          <div v-if="detailData?.parseError" class="drawer-block">
            <div class="block-title">解析错误</div>
            <pre class="code-block">{{ detailData.parseError }}</pre>
          </div>

          <div v-if="detailData?.parseResult" class="drawer-block">
            <div class="block-title">OCR 结果预览</div>
            <pre class="code-block">{{ detailData.parseResult.markdownPreview || '--' }}</pre>
          </div>
        </template>
      </el-skeleton>
    </el-drawer>

    <el-drawer v-model="metadataVisible" size="62%" destroy-on-close>
      <template #header>
        <div class="drawer-title">解析元数据</div>
      </template>

      <el-skeleton :loading="metadataLoading" :rows="8" animated>
        <template #default>
          <el-descriptions :column="2" border>
            <el-descriptions-item label="文件ID">{{ metadataData?.fileId ?? '--' }}</el-descriptions-item>
            <el-descriptions-item label="解析引擎">{{ metadataData?.parseEngine || '--' }}</el-descriptions-item>
            <el-descriptions-item label="页数">{{ safeNumber(metadataData?.pageCount) }}</el-descriptions-item>
            <el-descriptions-item label="解析时间">{{ formatDateTimeSafe(metadataData?.parseTime) }}</el-descriptions-item>
            <el-descriptions-item label="内容块数量">{{ safeNumber(metadataData?.contentBlockCount) }}</el-descriptions-item>
            <el-descriptions-item label="向量块数量">{{ safeNumber(metadataData?.vectorChunkCount) }}</el-descriptions-item>
          </el-descriptions>

          <div class="drawer-block">
            <div class="block-title">Markdown 内容</div>
            <pre class="code-block">{{ metadataData?.markdownContent || '--' }}</pre>
          </div>

          <div class="drawer-block">
            <div class="block-title">OCR JSON 摘要</div>
            <pre class="code-block">{{ metadataData?.parseJsonPreview || '--' }}</pre>
          </div>
        </template>
      </el-skeleton>
    </el-drawer>

    <el-drawer v-model="contentsVisible" size="72%" destroy-on-close>
      <template #header>
        <div class="drawer-title">结构化内容分页</div>
      </template>

      <div class="drawer-toolbar">
        <el-select v-model="contentsQuery.contentType" clearable placeholder="筛选内容类型" @change="onContentsFilterChange">
          <el-option label="标题 title" value="title" />
          <el-option label="段落 paragraph" value="paragraph" />
          <el-option label="表格 table" value="table" />
          <el-option label="图片 image" value="image" />
          <el-option label="公式 formula" value="formula" />
        </el-select>
        <el-button :loading="contentsLoading" @click="onLoadContents">刷新</el-button>
      </div>

      <el-table v-loading="contentsLoading" :data="contentsRows" stripe>
        <el-table-column prop="id" label="ID" width="100" />
        <el-table-column prop="pageNo" label="页码" width="90" />
        <el-table-column prop="contentType" label="类型" width="120" />
        <el-table-column prop="sortNo" label="排序" width="90" />
        <el-table-column prop="contentTextPreview" label="文本预览" min-width="260" show-overflow-tooltip />
        <el-table-column label="JSON预览" min-width="280">
          <template #default="{ row }">
            <div class="json-preview">{{ row.contentJsonPreview }}</div>
          </template>
        </el-table-column>
      </el-table>

      <div class="pagination-wrap drawer-pagination">
        <el-pagination
          v-model:current-page="contentsPagination.pageNo"
          v-model:page-size="contentsPagination.pageSize"
          background
          layout="total, sizes, prev, pager, next, jumper"
          :page-sizes="[10, 20, 50, 100]"
          :total="contentsPagination.total"
          @current-change="onContentsPageChange"
          @size-change="onContentsPageSizeChange"
        />
      </div>
    </el-drawer>

    <input
      ref="uploadInputRef"
      class="hidden-file-input"
      type="file"
      accept=".pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png"
      @change="onSelectUploadFile"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue';
import { ElMessage, ElMessageBox, type TableInstance } from 'element-plus';
import { ArrowDown, RefreshRight, Search, UploadFilled } from '@element-plus/icons-vue';
import type {
  FileContentItem,
  FileMetadataVo,
  FilePageVo,
  FileParseStatus,
  FileRecordVo,
  FileVectorStatus
} from '@/api/contracts';
import { fileApi } from '@/api/modules/file-api';
import { formatDateTime } from '@/utils/format-date';

interface FileQuery {
  keyword: string;
}

interface PaginationState {
  pageNo: number;
  pageSize: number;
  total: number;
}

type RowCommand = 'metadata' | 'contents' | 'rename' | 'delete';

const ALLOWED_FILE_EXTENSIONS = ['pdf', 'jpg', 'jpeg', 'png'];
const MAX_UPLOAD_SIZE = 50 * 1024 * 1024;

const uploadInputRef = ref<HTMLInputElement>();
const fileTableRef = ref<TableInstance>();

const query = reactive<FileQuery>({
  keyword: ''
});
const pagination = reactive<PaginationState>({
  pageNo: 1,
  pageSize: 20,
  total: 0
});

const files = ref<FileRecordVo[]>([]);
const loadingList = ref(false);
const refreshing = ref(false);

const uploading = ref(false);
const uploadProgress = ref(0);
const uploadingFileName = ref('');

const selectedFileIds = ref<number[]>([]);
const batchDeleting = ref(false);

const parseLoadingId = ref<number | null>(null);
const retryLoadingId = ref<number | null>(null);

const detailVisible = ref(false);
const detailLoading = ref(false);
const detailData = ref<FileRecordVo | null>(null);

const metadataVisible = ref(false);
const metadataLoading = ref(false);
const metadataData = ref<FileMetadataVo | null>(null);

const contentsVisible = ref(false);
const contentsLoading = ref(false);
const contentsFileId = ref<number>(0);
const contentsRows = ref<FileContentItem[]>([]);
const contentsQuery = reactive({
  contentType: ''
});
const contentsPagination = reactive<PaginationState>({
  pageNo: 1,
  pageSize: 20,
  total: 0
});

const hasSelection = computed(() => selectedFileIds.value.length > 0);

onMounted(() => {
  void loadFiles();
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

function normalizeParseStatus(input: unknown): FileParseStatus {
  const status = safeNumber(input);
  if (status === 0 || status === 1 || status === 2 || status === 3) {
    return status;
  }
  return 0;
}

function normalizeVectorStatus(input: unknown): FileVectorStatus | string {
  if (typeof input === 'string' && input.trim()) {
    return input.trim();
  }
  return 'PENDING';
}

function normalizeFileRecord(input: Partial<FileRecordVo>): FileRecordVo {
  return {
    fileId: safeNumber(input.fileId),
    fileName: input.fileName || '--',
    fileType: input.fileType || '--',
    fileSize: safeNumber(input.fileSize),
    ossUrl: input.ossUrl || '',
    parseStatus: normalizeParseStatus(input.parseStatus),
    parseStatusName: input.parseStatusName || '',
    vectorStatus: normalizeVectorStatus(input.vectorStatus),
    vectorStatusName: input.vectorStatusName || '',
    vectorChunkCount: safeNumber(input.vectorChunkCount),
    contentBlockCount: safeNumber(input.contentBlockCount),
    parseTaskNo: input.parseTaskNo || '--',
    parseError: input.parseError || null,
    uploadTime: input.uploadTime || '',
    parsedAt: input.parsedAt || null,
    parseResult: input.parseResult || null
  };
}

function formatDateTimeSafe(value?: string | null): string {
  if (!value) {
    return '--';
  }
  return formatDateTime(value);
}

function formatFileSize(fileSize?: number): string {
  const size = safeNumber(fileSize);
  if (size <= 0) {
    return '--';
  }

  if (size >= 1024 * 1024 * 1024) {
    return `${(size / (1024 * 1024 * 1024)).toFixed(2)}GB`;
  }
  if (size >= 1024 * 1024) {
    return `${(size / (1024 * 1024)).toFixed(2)}MB`;
  }
  if (size >= 1024) {
    return `${(size / 1024).toFixed(2)}KB`;
  }
  return `${size}B`;
}

function parseStatusText(status?: FileParseStatus, parseStatusName?: string): string {
  if (parseStatusName) {
    return parseStatusName;
  }
  if (status === 1) {
    return '解析中';
  }
  if (status === 2) {
    return '解析成功';
  }
  if (status === 3) {
    return '解析失败';
  }
  return '未解析';
}

function parseStatusTagType(status?: FileParseStatus): 'info' | 'warning' | 'success' | 'danger' {
  if (status === 2) {
    return 'success';
  }
  if (status === 1) {
    return 'warning';
  }
  if (status === 3) {
    return 'danger';
  }
  return 'info';
}

function vectorStatusText(vectorStatus?: FileVectorStatus | string, vectorStatusName?: string): string {
  if (vectorStatusName) {
    return vectorStatusName;
  }
  if (vectorStatus === 'READY') {
    return '构建成功';
  }
  if (vectorStatus === 'BUILDING') {
    return '构建中';
  }
  if (vectorStatus === 'FAILED') {
    return '构建失败';
  }
  if (vectorStatus === 'EMPTY') {
    return '无可构建向量';
  }
  if (vectorStatus === 'PENDING') {
    return '待构建';
  }
  return vectorStatus || '--';
}

function vectorStatusTagType(vectorStatus?: FileVectorStatus | string): 'info' | 'warning' | 'success' | 'danger' {
  if (vectorStatus === 'READY') {
    return 'success';
  }
  if (vectorStatus === 'BUILDING') {
    return 'warning';
  }
  if (vectorStatus === 'FAILED') {
    return 'danger';
  }
  return 'info';
}

function canStartParse(status: FileParseStatus): boolean {
  return status === 0;
}

function canRetryParse(status: FileParseStatus): boolean {
  return status === 3;
}

function onSelectionChange(rows: FileRecordVo[]): void {
  selectedFileIds.value = rows.map((item) => item.fileId);
}

async function loadFiles(): Promise<void> {
  loadingList.value = true;
  try {
    const response: FilePageVo = await fileApi.page({
      pageNo: pagination.pageNo,
      pageSize: pagination.pageSize,
      keyword: query.keyword.trim() || undefined
    });

    pagination.pageNo = safeNumber(response.pageNo) || 1;
    pagination.pageSize = safeNumber(response.pageSize) || pagination.pageSize;
    pagination.total = safeNumber(response.total);
    files.value = (response.records || []).map(normalizeFileRecord);

    const selectedSet = new Set(selectedFileIds.value);
    selectedFileIds.value = files.value.filter((row) => selectedSet.has(row.fileId)).map((row) => row.fileId);

    await nextTick();
    if (fileTableRef.value) {
      fileTableRef.value.clearSelection();
      for (const row of files.value) {
        if (selectedSet.has(row.fileId)) {
          fileTableRef.value.toggleRowSelection(row, true);
        }
      }
    }
  } finally {
    loadingList.value = false;
  }
}

async function onRefreshList(): Promise<void> {
  refreshing.value = true;
  try {
    await loadFiles();
  } finally {
    refreshing.value = false;
  }
}

function onSearch(): void {
  pagination.pageNo = 1;
  void loadFiles();
}

function onPageChange(pageNo: number): void {
  pagination.pageNo = pageNo;
  void loadFiles();
}

function onPageSizeChange(pageSize: number): void {
  pagination.pageSize = pageSize;
  pagination.pageNo = 1;
  void loadFiles();
}

function isAllowedUploadFile(file: File): boolean {
  const ext = file.name.split('.').pop()?.toLowerCase() || '';
  return ALLOWED_FILE_EXTENSIONS.includes(ext);
}

function onOpenUploadPicker(): void {
  if (uploading.value) {
    ElMessage.info('文件上传中，请稍候');
    return;
  }
  uploadInputRef.value?.click();
}

async function onSelectUploadFile(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';

  if (!file) {
    return;
  }

  if (!isAllowedUploadFile(file)) {
    ElMessage.warning('仅支持 pdf/jpg/jpeg/png');
    return;
  }
  if (file.size > MAX_UPLOAD_SIZE) {
    ElMessage.warning('文件大小不能超过 50MB');
    return;
  }

  uploading.value = true;
  uploadProgress.value = 0;
  uploadingFileName.value = file.name;

  try {
    const uploaded = await fileApi.upload(file, (percent) => {
      uploadProgress.value = percent;
    });

    uploadProgress.value = 100;
    ElMessage.success(`上传成功：${uploaded.fileName}`);
    pagination.pageNo = 1;
    await loadFiles();
  } finally {
    uploading.value = false;
  }
}

async function onStartParse(row: FileRecordVo): Promise<void> {
  parseLoadingId.value = row.fileId;
  try {
    await fileApi.startParse(row.fileId);
    ElMessage.success('已提交解析任务');
    await loadFiles();
  } finally {
    parseLoadingId.value = null;
  }
}

async function onRetryParse(row: FileRecordVo): Promise<void> {
  retryLoadingId.value = row.fileId;
  try {
    await fileApi.retryParse(row.fileId);
    ElMessage.success('已提交重试解析任务');
    await loadFiles();
  } finally {
    retryLoadingId.value = null;
  }
}

async function onRenameFile(row: FileRecordVo): Promise<void> {
  const { value } = await ElMessageBox.prompt('请输入新的文件名', '文件重命名', {
    inputValue: row.fileName,
    inputPattern: /^.+$/,
    inputErrorMessage: '文件名不能为空'
  });

  const nextName = value.trim();
  if (!nextName || nextName === row.fileName) {
    return;
  }

  await fileApi.rename(row.fileId, { fileName: nextName });
  ElMessage.success('重命名成功');
  await loadFiles();

  if (detailVisible.value && detailData.value?.fileId === row.fileId) {
    await loadDetail(row.fileId);
  }
}

async function onDeleteFile(row: FileRecordVo): Promise<void> {
  await ElMessageBox.confirm(`确认删除文件「${row.fileName}」？该操作为逻辑删除。`, '删除确认', {
    type: 'warning',
    confirmButtonText: '确认删除',
    cancelButtonText: '取消'
  });

  await fileApi.delete(row.fileId);
  ElMessage.success('删除成功');

  selectedFileIds.value = selectedFileIds.value.filter((id) => id !== row.fileId);
  if (files.value.length <= 1 && pagination.pageNo > 1) {
    pagination.pageNo -= 1;
  }
  await loadFiles();
}

async function onBatchDelete(): Promise<void> {
  if (!hasSelection.value) {
    return;
  }

  await ElMessageBox.confirm(`确认批量删除已选 ${selectedFileIds.value.length} 个文件？`, '批量删除确认', {
    type: 'warning',
    confirmButtonText: '确认删除',
    cancelButtonText: '取消'
  });

  batchDeleting.value = true;
  try {
    const response = await fileApi.batchDelete({
      fileIds: selectedFileIds.value
    });
    ElMessage.success(`批量删除完成：删除 ${safeNumber(response.deletedCount)} 条`);
    selectedFileIds.value = [];
    await loadFiles();
  } finally {
    batchDeleting.value = false;
  }
}

function onRowCommand(command: string, row: FileRecordVo): void {
  const normalized = command as RowCommand;
  if (normalized === 'metadata') {
    void onOpenMetadata(row.fileId);
    return;
  }
  if (normalized === 'contents') {
    void onOpenContents(row.fileId);
    return;
  }
  if (normalized === 'rename') {
    void onRenameFile(row);
    return;
  }
  if (normalized === 'delete') {
    void onDeleteFile(row);
  }
}

async function loadDetail(fileId: number): Promise<void> {
  detailLoading.value = true;
  try {
    const response = await fileApi.detail(fileId);
    detailData.value = normalizeFileRecord(response);
  } finally {
    detailLoading.value = false;
  }
}

async function onOpenDetail(fileId: number): Promise<void> {
  detailVisible.value = true;
  await loadDetail(fileId);
}

async function loadMetadata(fileId: number): Promise<void> {
  metadataLoading.value = true;
  try {
    metadataData.value = await fileApi.metadata(fileId);
  } finally {
    metadataLoading.value = false;
  }
}

async function onOpenMetadata(fileId: number): Promise<void> {
  metadataVisible.value = true;
  await loadMetadata(fileId);
}

async function loadContents(): Promise<void> {
  if (!contentsFileId.value) {
    return;
  }

  contentsLoading.value = true;
  try {
    const response = await fileApi.contents(contentsFileId.value, {
      pageNo: contentsPagination.pageNo,
      pageSize: contentsPagination.pageSize,
      contentType: contentsQuery.contentType || undefined
    });

    contentsPagination.pageNo = safeNumber(response.pageNo) || 1;
    contentsPagination.pageSize = safeNumber(response.pageSize) || contentsPagination.pageSize;
    contentsPagination.total = safeNumber(response.total);
    contentsRows.value = response.records || [];
  } finally {
    contentsLoading.value = false;
  }
}

async function onOpenContents(fileId: number): Promise<void> {
  contentsFileId.value = fileId;
  contentsPagination.pageNo = 1;
  contentsVisible.value = true;
  await loadContents();
}

function onLoadContents(): void {
  void loadContents();
}

function onContentsFilterChange(): void {
  contentsPagination.pageNo = 1;
  void loadContents();
}

function onContentsPageChange(pageNo: number): void {
  contentsPagination.pageNo = pageNo;
  void loadContents();
}

function onContentsPageSizeChange(pageSize: number): void {
  contentsPagination.pageSize = pageSize;
  contentsPagination.pageNo = 1;
  void loadContents();
}
</script>

<style scoped lang="scss">
.page-wrap {
  display: grid;
  gap: 16px;
  animation: fade-slide-in 240ms ease;
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.tip-alert {
  margin-top: -4px;
}

.upload-card {
  border-style: dashed;
}

.upload-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  gap: 8px;
}

.upload-name {
  min-width: 0;
  color: var(--color-text-primary);
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.upload-progress {
  color: #2f6fed;
  font-size: 13px;
  font-weight: 600;
}

.toolbar-line {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.toolbar-search {
  max-width: 320px;
}

.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.row-action-line {
  display: flex;
  align-items: center;
  gap: 2px;
}

.pagination-wrap {
  margin-top: 14px;
  display: flex;
  justify-content: flex-end;
}

.drawer-title {
  font-size: 16px;
  font-weight: 600;
  color: var(--color-text-primary);
}

.drawer-block {
  margin-top: 14px;
}

.block-title {
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--color-text-secondary);
}

.code-block {
  margin: 0;
  border-radius: 10px;
  border: 1px solid rgba(27, 51, 90, 0.1);
  background: #f8fbff;
  padding: 10px 12px;
  max-height: 260px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.6;
  font-size: 13px;
  color: #1f2d42;
}

.drawer-toolbar {
  margin-bottom: 12px;
  display: flex;
  align-items: center;
  gap: 10px;
}

.json-preview {
  max-height: 54px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #495b79;
  font-size: 13px;
}

.drawer-pagination {
  margin-top: 16px;
}

.hidden-file-input {
  display: none;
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

@media (max-width: 1024px) {
  .toolbar-line {
    flex-direction: column;
    align-items: stretch;
  }

  .toolbar-search {
    max-width: 100%;
  }

  .pagination-wrap {
    justify-content: flex-start;
  }
}
</style>
