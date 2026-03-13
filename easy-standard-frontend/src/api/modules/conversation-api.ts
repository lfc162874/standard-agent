import http, { unwrapResponse } from '@/api/http';
import type {
  ApiResponse,
  ConversationChatRequest,
  ConversationChatResponse,
  ConversationCreateRequest,
  ConversationCreateResponse,
  ConversationDetail,
  ConversationSummary
} from '@/api/contracts';

export const conversationApi = {
  create(payload: ConversationCreateRequest = {}): Promise<ConversationCreateResponse> {
    return http.post<ApiResponse<ConversationCreateResponse>>('/conversations', payload, { timeout: 20000 }).then(unwrapResponse);
  },
  list(): Promise<ConversationSummary[]> {
    return http.get<ApiResponse<ConversationSummary[]>>('/conversations', { timeout: 20000 }).then(unwrapResponse);
  },
  detail(id: number): Promise<ConversationDetail> {
    return http.get<ApiResponse<ConversationDetail>>(`/conversations/${id}`, { timeout: 25000 }).then(unwrapResponse);
  },
  chat(id: number, payload: ConversationChatRequest): Promise<ConversationChatResponse> {
    return http
      .post<ApiResponse<ConversationChatResponse>>(`/conversations/${id}/chat`, payload, { timeout: 120000 })
      .then(unwrapResponse);
  }
};
