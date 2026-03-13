import http, { unwrapResponse } from '@/api/http';
import type {
  ApiResponse,
  VectorBuildRequest,
  VectorBuildResponse,
  VectorIndexType,
  VectorMetaBatchReindexRequest,
  VectorMetaSourcePage,
  VectorMetaSourceQuery,
  VectorIndexVersionItem,
  VectorReindexSourceRequest,
  VectorSwitchAliasRequest,
  VectorSwitchAliasResponse,
  VectorTaskItem
} from '@/api/contracts';

const LONG_TASK_TIMEOUT = 120000;
const LIST_TIMEOUT = 30000;
const ACTION_TIMEOUT = 60000;

export const vectorApi = {
  startBuild(payload: VectorBuildRequest): Promise<VectorBuildResponse> {
    return http
      .post<ApiResponse<VectorBuildResponse>>('/vector/tasks/build', payload, { timeout: LONG_TASK_TIMEOUT })
      .then(unwrapResponse);
  },
  listTasks(indexType?: VectorIndexType): Promise<VectorTaskItem[]> {
    return http
      .get<ApiResponse<VectorTaskItem[]>>('/vector/tasks', {
        timeout: LIST_TIMEOUT,
        params: indexType ? { indexType } : undefined
      })
      .then(unwrapResponse);
  },
  getTask(taskNo: string): Promise<VectorTaskItem> {
    return http
      .get<ApiResponse<VectorTaskItem>>(`/vector/tasks/${encodeURIComponent(taskNo)}`, { timeout: LIST_TIMEOUT })
      .then(unwrapResponse);
  },
  listVersions(indexType?: VectorIndexType): Promise<VectorIndexVersionItem[]> {
    return http
      .get<ApiResponse<VectorIndexVersionItem[]>>('/vector/index-versions', {
        timeout: LIST_TIMEOUT,
        params: indexType ? { indexType } : undefined
      })
      .then(unwrapResponse);
  },
  switchAlias(payload: VectorSwitchAliasRequest): Promise<VectorSwitchAliasResponse> {
    return http
      .post<ApiResponse<VectorSwitchAliasResponse>>('/vector/index-versions/switch-alias', payload, {
        timeout: ACTION_TIMEOUT
      })
      .then(unwrapResponse);
  },
  reindexSource(payload: VectorReindexSourceRequest): Promise<null> {
    return http
      .post<ApiResponse<null>>('/vector/reindex-source', payload, { timeout: ACTION_TIMEOUT })
      .then(unwrapResponse);
  },
  listMetaSources(params: VectorMetaSourceQuery = {}): Promise<VectorMetaSourcePage> {
    return http
      .get<ApiResponse<VectorMetaSourcePage>>('/vector/meta/sources', {
        timeout: LIST_TIMEOUT,
        params
      })
      .then(unwrapResponse);
  },
  reindexMetaBatch(payload: VectorMetaBatchReindexRequest): Promise<VectorBuildResponse> {
    return http
      .post<ApiResponse<VectorBuildResponse>>('/vector/meta/reindex-batch', payload, { timeout: LONG_TASK_TIMEOUT })
      .then(unwrapResponse);
  }
};
