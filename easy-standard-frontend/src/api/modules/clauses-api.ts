import http, { unwrapResponse } from '@/api/http';
import type { ApiResponse, ClauseSearchRequest, ClauseVo } from '@/api/contracts';

export const clausesApi = {
  getById(id: number): Promise<ClauseVo> {
    return http.get<ApiResponse<ClauseVo>>(`/clauses/${id}`).then(unwrapResponse);
  },
  search(payload: ClauseSearchRequest): Promise<ClauseVo[]> {
    return http.post<ApiResponse<ClauseVo[]>>('/clauses/search', payload).then(unwrapResponse);
  }
};
