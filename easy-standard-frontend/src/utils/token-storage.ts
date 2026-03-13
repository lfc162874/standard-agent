import type { LoginVo } from '@/api/contracts';

const ACCESS_TOKEN_KEY = 'easy_standard_access_token';
const REFRESH_TOKEN_KEY = 'easy_standard_refresh_token';
const TOKEN_TYPE_KEY = 'easy_standard_token_type';
const USER_KEY = 'easy_standard_user_profile';

function canUseStorage(): boolean {
  return typeof window !== 'undefined' && Boolean(window.localStorage);
}

export function persistAuthSession(session: LoginVo): void {
  if (!canUseStorage()) {
    return;
  }

  window.localStorage.setItem(ACCESS_TOKEN_KEY, session.accessToken);
  window.localStorage.setItem(REFRESH_TOKEN_KEY, session.refreshToken);
  window.localStorage.setItem(TOKEN_TYPE_KEY, session.tokenType ?? 'Bearer');
  window.localStorage.setItem(USER_KEY, JSON.stringify(session.user));
}

export function setStoredUserProfile(user: LoginVo['user']): void {
  if (!canUseStorage()) {
    return;
  }
  window.localStorage.setItem(USER_KEY, JSON.stringify(user));
}

export function clearAuthSession(): void {
  if (!canUseStorage()) {
    return;
  }

  window.localStorage.removeItem(ACCESS_TOKEN_KEY);
  window.localStorage.removeItem(REFRESH_TOKEN_KEY);
  window.localStorage.removeItem(TOKEN_TYPE_KEY);
  window.localStorage.removeItem(USER_KEY);
}

export function getAccessToken(): string {
  if (!canUseStorage()) {
    return '';
  }
  return window.localStorage.getItem(ACCESS_TOKEN_KEY) ?? '';
}

export function getRefreshToken(): string {
  if (!canUseStorage()) {
    return '';
  }
  return window.localStorage.getItem(REFRESH_TOKEN_KEY) ?? '';
}

export function getTokenType(): string {
  if (!canUseStorage()) {
    return 'Bearer';
  }
  return window.localStorage.getItem(TOKEN_TYPE_KEY) ?? 'Bearer';
}

export function getStoredUserJson(): string {
  if (!canUseStorage()) {
    return '';
  }
  return window.localStorage.getItem(USER_KEY) ?? '';
}

export function hasAccessToken(): boolean {
  return Boolean(getAccessToken());
}
