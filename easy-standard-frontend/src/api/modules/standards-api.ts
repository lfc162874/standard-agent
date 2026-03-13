import http, { unwrapResponse } from '@/api/http';
import type {
  ApiResponse,
  StandardDiffRequest,
  StandardDiffVo,
  StandardDraftRequest,
  StandardDraftVo
} from '@/api/contracts';

export const standardsApi = {
  diff(payload: StandardDiffRequest): Promise<StandardDiffVo> {
    return http.post<ApiResponse<StandardDiffVo>>('/standards/diff', payload).then(unwrapResponse);
  },
  draft(payload: StandardDraftRequest): Promise<StandardDraftVo> {
    return http.post<ApiResponse<StandardDraftVo>>('/standards/draft', payload).then(unwrapResponse);
  }
};
