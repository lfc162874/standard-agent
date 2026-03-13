import type { AxiosProgressEvent } from 'axios';
import http, { unwrapResponse } from '@/api/http';
import type {
  ApiResponse,
  FileBatchDeleteRequest,
  FileBatchDeleteVo,
  FileContentsPageVo,
  FileContentsQuery,
  FileDeleteVo,
  FileMetadataVo,
  FilePageQuery,
  FilePageVo,
  FileRecordVo,
  FileRenameRequest,
  FileUploadVo
} from '@/api/contracts';

const FILE_UPLOAD_TIMEOUT = 180000;
const FILE_ACTION_TIMEOUT = 60000;
const FILE_LIST_TIMEOUT = 30000;

export const fileApi = {
  upload(file: File, onProgress?: (percent: number, event: AxiosProgressEvent) => void): Promise<FileUploadVo> {
    const formData = new FormData();
    formData.append('file', file);

    return http
      .post<ApiResponse<FileUploadVo>>('/file/upload', formData, {
        timeout: FILE_UPLOAD_TIMEOUT,
        onUploadProgress: (event) => {
          const total = event.total ?? file.size;
          const percent = total > 0 ? Math.min(100, Math.round((event.loaded / total) * 100)) : 0;
          onProgress?.(percent, event);
        }
      })
      .then(unwrapResponse);
  },
  page(params: FilePageQuery = {}): Promise<FilePageVo> {
    return http
      .get<ApiResponse<FilePageVo>>('/file/page', {
        timeout: FILE_LIST_TIMEOUT,
        params
      })
      .then(unwrapResponse);
  },
  detail(fileId: number): Promise<FileRecordVo> {
    return http
      .get<ApiResponse<FileRecordVo>>(`/file/${fileId}`, { timeout: FILE_LIST_TIMEOUT })
      .then(unwrapResponse);
  },
  startParse(fileId: number): Promise<FileUploadVo> {
    return http
      .post<ApiResponse<FileUploadVo>>(`/file/${fileId}/parse/start`, null, { timeout: FILE_ACTION_TIMEOUT })
      .then(unwrapResponse);
  },
  retryParse(fileId: number): Promise<FileUploadVo> {
    return http
      .post<ApiResponse<FileUploadVo>>(`/file/${fileId}/parse/retry`, null, { timeout: FILE_ACTION_TIMEOUT })
      .then(unwrapResponse);
  },
  rename(fileId: number, payload: FileRenameRequest): Promise<FileUploadVo> {
    return http
      .put<ApiResponse<FileUploadVo>>(`/file/${fileId}/name`, payload, { timeout: FILE_ACTION_TIMEOUT })
      .then(unwrapResponse);
  },
  delete(fileId: number): Promise<FileDeleteVo> {
    return http
      .delete<ApiResponse<FileDeleteVo>>(`/file/${fileId}`, { timeout: FILE_ACTION_TIMEOUT })
      .then(unwrapResponse);
  },
  batchDelete(payload: FileBatchDeleteRequest): Promise<FileBatchDeleteVo> {
    return http
      .post<ApiResponse<FileBatchDeleteVo>>('/file/batch-delete', payload, { timeout: FILE_ACTION_TIMEOUT })
      .then(unwrapResponse);
  },
  metadata(fileId: number): Promise<FileMetadataVo> {
    return http
      .get<ApiResponse<FileMetadataVo>>(`/file/${fileId}/metadata`, { timeout: FILE_LIST_TIMEOUT })
      .then(unwrapResponse);
  },
  contents(fileId: number, params: FileContentsQuery = {}): Promise<FileContentsPageVo> {
    return http
      .get<ApiResponse<FileContentsPageVo>>(`/file/${fileId}/contents`, {
        timeout: FILE_LIST_TIMEOUT,
        params
      })
      .then(unwrapResponse);
  }
};
