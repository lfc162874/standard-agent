import http, { unwrapResponse } from '@/api/http';
import type {
  ApiResponse,
  ChangePasswordRequest,
  LoginRequest,
  LoginVo,
  RefreshTokenRequest,
  RegisterRequest,
  UserProfileVo
} from '@/api/contracts';

export const authApi = {
  register(payload: RegisterRequest): Promise<UserProfileVo> {
    return http.post<ApiResponse<UserProfileVo>>('/auth/register', payload).then(unwrapResponse);
  },
  login(payload: LoginRequest): Promise<LoginVo> {
    return http.post<ApiResponse<LoginVo>>('/auth/login', payload).then(unwrapResponse);
  },
  refresh(payload: RefreshTokenRequest): Promise<LoginVo> {
    return http.post<ApiResponse<LoginVo>>('/auth/refresh', payload).then(unwrapResponse);
  },
  me(): Promise<UserProfileVo> {
    return http.get<ApiResponse<UserProfileVo>>('/auth/me').then(unwrapResponse);
  },
  logout(): Promise<void> {
    return http.post<ApiResponse<void>>('/auth/logout').then(unwrapResponse);
  },
  changePassword(payload: ChangePasswordRequest): Promise<void> {
    return http.post<ApiResponse<void>>('/auth/change-password', payload).then(unwrapResponse);
  }
};
