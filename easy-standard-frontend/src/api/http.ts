import axios, {
  AxiosHeaders,
  type AxiosError,
  type AxiosResponse,
  type InternalAxiosRequestConfig
} from 'axios';
import { ElMessage } from 'element-plus';
import type { ApiResponse, LoginVo } from './contracts';
import { logger } from '@/utils/logger';
import {
  clearAuthSession,
  getAccessToken,
  getRefreshToken,
  getTokenType,
  persistAuthSession
} from '@/utils/token-storage';

interface ErrorPayload {
  message?: string;
}

interface RetryableRequestConfig extends InternalAxiosRequestConfig {
  _retry?: boolean;
}

const DEFAULT_REQUEST_TIMEOUT = 20000;

const http = axios.create({
  baseURL: '/agent-backend',
  timeout: DEFAULT_REQUEST_TIMEOUT
});

let refreshRequest: Promise<string | null> | null = null;

function isAuthEndpoint(url: string): boolean {
  return url.startsWith('/auth/login') || url.startsWith('/auth/register') || url.startsWith('/auth/refresh');
}

function shouldAttachAuthToken(url: string): boolean {
  return !isAuthEndpoint(url);
}

function shouldTryRefresh(config: RetryableRequestConfig, status?: number): boolean {
  if (status !== 401 || config._retry) {
    return false;
  }

  const requestUrl = config.url ?? '';
  if (!requestUrl || isAuthEndpoint(requestUrl)) {
    return false;
  }

  return Boolean(getRefreshToken());
}

function setAuthorizationHeader(config: RetryableRequestConfig, accessToken: string): void {
  const tokenType = getTokenType() || 'Bearer';
  const authorization = `${tokenType} ${accessToken}`;

  if (!config.headers) {
    config.headers = new AxiosHeaders();
  }

  if (config.headers instanceof AxiosHeaders) {
    config.headers.set('Authorization', authorization);
    return;
  }

  config.headers.Authorization = authorization;
}

async function refreshAccessToken(): Promise<string | null> {
  const refreshToken = getRefreshToken();
  if (!refreshToken) {
    return null;
  }

  try {
    const response = await axios.post<ApiResponse<LoginVo>>('/agent-backend/auth/refresh', {
      refreshToken
    });
    const payload = response.data;

    if (!payload.success || !payload.data?.accessToken) {
      clearAuthSession();
      return null;
    }

    persistAuthSession(payload.data);
    return payload.data.accessToken;
  } catch {
    clearAuthSession();
    return null;
  }
}

function redirectToLogin(): void {
  if (typeof window === 'undefined') {
    return;
  }

  if (window.location.pathname !== '/login') {
    window.location.href = '/login';
  }
}

http.interceptors.request.use((config) => {
  const url = config.url ?? '';

  if (import.meta.env.DEV) {
    logger.debug(`[HTTP] ${config.method?.toUpperCase()} ${url}`);
  }

  if (shouldAttachAuthToken(url)) {
    const accessToken = getAccessToken();
    if (accessToken) {
      setAuthorizationHeader(config as RetryableRequestConfig, accessToken);
    }
  }

  return config;
});

http.interceptors.response.use(
  (response) => response,
  async (error: AxiosError<ErrorPayload>) => {
    const config = error.config as RetryableRequestConfig | undefined;
    const status = error.response?.status;

    if (config && shouldTryRefresh(config, status)) {
      config._retry = true;

      if (!refreshRequest) {
        refreshRequest = refreshAccessToken().finally(() => {
          refreshRequest = null;
        });
      }

      const nextAccessToken = await refreshRequest;
      if (nextAccessToken) {
        setAuthorizationHeader(config, nextAccessToken);
        return http(config);
      }

      redirectToLogin();
      return Promise.reject(error);
    }

    if (status === 401 && !isAuthEndpoint(config?.url ?? '')) {
      clearAuthSession();
      redirectToLogin();
      return Promise.reject(error);
    }

    const timeoutMs = config?.timeout ?? DEFAULT_REQUEST_TIMEOUT;
    const isTimeoutError = error.code === 'ECONNABORTED' || error.message.toLowerCase().includes('timeout');
    const message = isTimeoutError
      ? `请求超时（${timeoutMs}ms），请稍后重试`
      : error.response?.data?.message ?? error.message ?? '网络异常，请稍后重试';
    ElMessage.error(message);
    return Promise.reject(error);
  }
);

export function unwrapResponse<T>(response: AxiosResponse<ApiResponse<T>>): T {
  const payload = response.data;

  if (!payload.success) {
    const message = payload.message || '接口返回失败';
    ElMessage.error(message);
    throw new Error(message);
  }

  return payload.data;
}

export default http;
