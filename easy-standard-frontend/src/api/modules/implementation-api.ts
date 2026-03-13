import http, { unwrapResponse } from '@/api/http';
import type { ApiResponse, ImplementationRequest, ImplementationVo } from '@/api/contracts';

export const implementationApi = {
  generate(payload: ImplementationRequest): Promise<ImplementationVo> {
    return http.post<ApiResponse<ImplementationVo>>('/implementation', payload).then(unwrapResponse);
  }
};
