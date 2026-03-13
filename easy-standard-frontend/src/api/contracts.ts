export interface ApiResponse<T> {
  success: boolean;
  code: string;
  message: string;
  data: T;
  timestamp: string;
}

export interface UserProfileVo {
  id: number;
  username: string;
  nickname: string;
  roleCode: string;
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface RegisterRequest {
  username: string;
  password: string;
  nickname: string;
}

export interface RefreshTokenRequest {
  refreshToken: string;
}

export interface ChangePasswordRequest {
  oldPassword: string;
  newPassword: string;
}

export interface LoginVo {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  refreshExpiresIn: number;
  user: UserProfileVo;
}

export interface AskRequest {
  question: string;
}

export interface RagAskRequest extends AskRequest {
  topK?: number;
  conversationId?: number;
}

export type AgentQueryMode = 'AUTO' | 'LOOKUP' | 'QA' | 'SUMMARY' | 'COMPARE';

export interface AgentQueryStreamRequest extends AskRequest {
  mode?: AgentQueryMode;
  fileIds?: number[];
  conversationId?: number;
  topK?: number;
}

export interface RagReferenceItem {
  standard: string;
  clause: string;
  text: string;
  sourceType: string;
  sourceId: string;
  score: number;
}

export type FileParseStatus = 0 | 1 | 2 | 3;

export type FileVectorStatus = 'PENDING' | 'BUILDING' | 'READY' | 'EMPTY' | 'FAILED';

export interface FileParseResultPreview {
  parseEngine: string;
  pageCount: number;
  parseTime: string;
  markdownPreview: string;
}

export interface FileUploadVo {
  fileId: number;
  fileName: string;
  fileType: string;
  fileSize: number;
  ossUrl: string;
  parseStatus: FileParseStatus;
  parseTaskNo: string;
  uploadTime: string;
}

export interface FileRecordVo {
  fileId: number;
  fileName: string;
  fileType: string;
  fileSize: number;
  ossUrl: string;
  parseStatus: FileParseStatus;
  parseStatusName?: string;
  vectorStatus?: FileVectorStatus | string;
  vectorStatusName?: string;
  vectorChunkCount: number;
  contentBlockCount: number;
  parseTaskNo: string;
  parseError: string | null;
  uploadTime: string;
  parsedAt: string | null;
  parseResult: FileParseResultPreview | null;
}

export interface FilePageQuery {
  pageNo?: number;
  pageSize?: number;
  keyword?: string;
}

export interface FilePageVo {
  pageNo: number;
  pageSize: number;
  total: number;
  records: FileRecordVo[];
}

export interface FileRenameRequest {
  fileName: string;
}

export interface FileDeleteVo {
  fileId: number;
  deleted: boolean;
}

export interface FileBatchDeleteRequest {
  fileIds: number[];
}

export interface FileBatchDeleteVo {
  requestedCount: number;
  deletedCount: number;
  deletedFileIds: number[];
  skippedFileIds: number[];
}

export interface FileMetadataVo {
  fileId: number;
  parseEngine: string;
  pageCount: number;
  parseTime: string;
  markdownContent: string;
  parseJsonPreview: string;
  contentBlockCount: number;
  vectorChunkCount: number;
}

export interface FileContentsQuery {
  pageNo?: number;
  pageSize?: number;
  contentType?: string;
}

export interface FileContentItem {
  id: number;
  pageNo: number;
  contentType: string;
  contentTextPreview: string;
  contentJsonPreview: string;
  sortNo: number;
}

export interface FileContentsPageVo {
  fileId: number;
  pageNo: number;
  pageSize: number;
  total: number;
  records: FileContentItem[];
}

export interface AskResponse {
  question: string;
  answer: string;
}

export interface ConversationCreateRequest {
  title?: string;
  modelName?: string;
}

export interface ConversationCreateResponse {
  id: number;
  title: string;
  modelName: string;
  createTime: string;
}

export interface ConversationSummary {
  id: number;
  title: string;
  modelName: string;
  updateTime: string;
}

export interface ConversationMessage {
  id: number;
  role: 'user' | 'assistant' | 'system';
  content: string;
  tokenCount: number;
  createTime: string;
}

export interface ConversationRelatedFile {
  fileId: number;
  fileName: string;
  fileType: string;
  fileSize: number;
  parseStatus: number;
  parseStatusName: string;
  bindSource: string;
  bindTime: string;
}

export interface ConversationDetail {
  id: number;
  title: string;
  modelName: string;
  updateTime: string;
  messages: ConversationMessage[];
  files?: ConversationRelatedFile[];
}

export interface ConversationChatRequest {
  message: string;
}

export interface ConversationChatResponse {
  conversationId: number;
  answer: string;
  modelName: string;
  updateTime: string;
}

export interface ClauseSearchRequest {
  question: string;
}

export interface ClauseVo {
  id: number;
  title: string;
  content: string;
}

export interface StandardDiffRequest {
  oldStandard: string;
  newStandard: string;
}

export interface StandardDiffVo {
  summary: string;
  detail: string;
}

export interface StandardDraftRequest {
  topic: string;
  background: string;
}

export interface StandardDraftVo {
  title: string;
  draftContent: string;
}

export interface ImplementationRequest {
  draftContent: string;
}

export interface ImplementationVo {
  suggestion: string;
}

export type VectorIndexType = 'META' | 'CLAUSE';

export type VectorBuildMode = 'FULL' | 'INCREMENTAL' | 'SELECTIVE';

export interface VectorBuildRequest {
  indexType: VectorIndexType;
  buildMode: VectorBuildMode;
  autoSwitchAlias?: boolean;
}

export interface VectorBuildResponse {
  taskNo: string;
  status: string;
  targetIndexName: string;
  submittedAt: string;
}

export interface VectorTaskItem {
  taskNo: string;
  indexType: VectorIndexType;
  buildMode: VectorBuildMode;
  targetIndexName: string;
  status: string;
  totalCount: number;
  successCount: number;
  failCount: number;
  progressPercent: number;
  startedAt: string | null;
  finishedAt: string | null;
  lastError: string | null;
  createdAt: string;
}

export interface VectorIndexVersionItem {
  indexType: VectorIndexType;
  indexName: string;
  aliasName: string;
  versionNo: number;
  status: string;
  isCurrent: number;
  docCount: number;
  switchedAt: string | null;
  createdAt: string;
}

export interface VectorSwitchAliasRequest {
  indexType: VectorIndexType;
  targetIndexName: string;
}

export interface VectorSwitchAliasResponse {
  indexType: VectorIndexType;
  aliasName: string;
  currentIndexName: string;
  switchedAt: string;
}

export interface VectorReindexSourceRequest {
  indexType: VectorIndexType;
  sourceId: string;
}

export interface VectorMetaSourceItem {
  sourceId: string;
  standardNo: string;
  standardName: string;
  updateTime: string;
}

export interface VectorMetaSourcePage {
  pageNo: number;
  pageSize: number;
  total: number;
  records: VectorMetaSourceItem[];
}

export interface VectorMetaSourceQuery {
  pageNo?: number;
  pageSize?: number;
  keyword?: string;
}

export interface VectorMetaBatchReindexRequest {
  sourceIds: string[];
}

export type KafkaClusterStatus = 'UP' | 'DEGRADED' | 'DOWN' | 'UNKNOWN';

export interface KafkaClusterOverview {
  clusterId: string;
  brokerCount: number;
  topicCount: number;
  consumerGroupCount: number;
  brokerAddresses: string[];
  status: KafkaClusterStatus;
}

export interface KafkaTopicItem {
  topicName: string;
  partitionCount: number;
  replicationFactor: number;
  internalTopic: boolean;
}

export interface KafkaTopicPage {
  pageNo: number;
  pageSize: number;
  total: number;
  records: KafkaTopicItem[];
}

export interface KafkaTopicQuery {
  pageNo?: number;
  pageSize?: number;
  keyword?: string;
}

export interface KafkaTopicPartitionDetail {
  partition: number;
  leaderId: number;
  leaderHost: string;
  leaderPort: number;
  replicaNodeIds: number[];
  isrNodeIds: number[];
}

export interface KafkaTopicDetail {
  topicName: string;
  partitionCount: number;
  replicationFactor: number;
  internalTopic: boolean;
  partitions: KafkaTopicPartitionDetail[];
}

export interface KafkaConsumerGroupItem {
  groupId: string;
  state: string;
  topics: string[];
  partitionCount: number;
  totalLag: number;
}

export interface KafkaConsumerGroupQuery {
  pageNo?: number;
  pageSize?: number;
  keyword?: string;
}

export interface KafkaConsumerGroupPage {
  pageNo: number;
  pageSize: number;
  total: number;
  records: KafkaConsumerGroupItem[];
}

export interface KafkaMessageItem {
  offset: number;
  partition: number;
  key: string;
  value: string;
  timestamp: string;
}

export interface KafkaMessageQuery {
  topic: string;
  partition?: number;
  limit?: number;
}

export interface KafkaConsumerLagItem {
  topic: string;
  partition: number;
  consumerOffset: number;
  latestOffset: number;
  lag: number;
}

export interface KafkaConsumerLagDetail {
  groupId: string;
  totalLag: number;
  records: KafkaConsumerLagItem[];
}

export interface KafkaRecentMessageResponse {
  topic: string;
  partition?: number;
  limit: number;
  returnedCount: number;
  records: KafkaMessageItem[];
}

export type StandardAuthoringMode = 'AUTO' | 'MANUAL';

export type StandardAuthoringTaskStatus =
  | 'PENDING'
  | 'PLANNING'
  | 'WRITING'
  | 'REVIEWING'
  | 'COMPOSING'
  | 'EXPORTING'
  | 'SUCCESS'
  | 'FAILED'
  | 'CANCELED';

export type StandardAuthoringSectionStatus = 'PENDING' | 'RUNNING' | 'SUCCESS' | 'FAILED';

export type StandardAuthoringExportStatus = 'PENDING' | 'RUNNING' | 'SUCCESS' | 'FAILED';

export interface StandardAuthoringCreateTaskRequest {
  topic: string;
  industry: string;
  standardType: string;
  conversationId?: number;
  fileIds?: number[];
  mode?: StandardAuthoringMode;
  autoExportWord?: boolean;
}

export interface StandardAuthoringCreateTaskResponse {
  taskNo: string;
  status: StandardAuthoringTaskStatus | string;
  progressPercent: number;
  createdAt: string;
}

export interface StandardAuthoringTaskDetail {
  taskNo: string;
  topic: string;
  industry: string;
  standardType: string;
  mode: StandardAuthoringMode | string;
  status: StandardAuthoringTaskStatus | string;
  currentNode: string | null;
  progressPercent: number;
  errorMessage: string | null;
  startedAt: string | null;
  finishedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface StandardAuthoringSectionSummary {
  sectionNo: string;
  sectionTitle: string;
  status: StandardAuthoringSectionStatus | string;
  wordCount: number;
  updatedAt: string | null;
}

export interface StandardAuthoringReferenceItem {
  refType: string;
  refSource: string;
  refId: string;
  refName: string;
  refUri: string | null;
  quoteText: string;
  score: number;
  pageNo: number | null;
  chunkId: string | null;
}

export interface StandardAuthoringSectionDetail {
  taskNo: string;
  sectionNo: string;
  sectionTitle: string;
  status: StandardAuthoringSectionStatus | string;
  contentMd: string;
  references: StandardAuthoringReferenceItem[];
  updatedAt: string | null;
}

export interface StandardAuthoringExportRecord {
  taskNo: string;
  fileName: string | null;
  ossUrl: string | null;
  fileSize: number;
  status: StandardAuthoringExportStatus | string;
  errorMessage: string | null;
  updatedAt: string | null;
}

export interface StandardAuthoringCancelTaskResponse {
  taskNo: string;
  canceled: boolean;
}

export interface StandardAuthoringAgentTraceItem {
  id: number;
  taskNo: string;
  agentKey: string;
  agentName: string;
  agentType: string;
  sectionNo: string | null;
  sectionTitle: string | null;
  status: 'RUNNING' | 'SUCCESS' | 'FAILED' | string;
  inputSummary: string | null;
  outputSummary: string | null;
  thinkingJson: string | null;
  errorMessage: string | null;
  startedAt: string | null;
  finishedAt: string | null;
  durationMs: number | null;
  updatedAt: string | null;
}

export interface StandardAuthoringSectionAggregate {
  taskNo: string;
  total: number;
  success: number;
  running: number;
  failed: number;
  pending: number;
}

export interface StandardAuthoringTaskStreamStartEvent {
  taskNo: string;
  message?: string;
}

export interface StandardAuthoringTaskStreamEndEvent {
  taskNo: string;
  status: StandardAuthoringTaskStatus | string;
  done: boolean;
}

export interface StandardAuthoringTaskStreamErrorEvent {
  message: string;
}
