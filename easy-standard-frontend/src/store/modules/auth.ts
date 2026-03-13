import { defineStore } from 'pinia';
import type { LoginRequest, LoginVo, UserProfileVo } from '@/api/contracts';
import { authApi } from '@/api/modules/auth-api';
import {
  clearAuthSession,
  getAccessToken,
  getRefreshToken,
  getStoredUserJson,
  getTokenType,
  persistAuthSession,
  setStoredUserProfile
} from '@/utils/token-storage';

interface AuthState {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  user: UserProfileVo | null;
}

function parseUserProfile(raw: string): UserProfileVo | null {
  if (!raw) {
    return null;
  }

  try {
    return JSON.parse(raw) as UserProfileVo;
  } catch {
    return null;
  }
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => ({
    accessToken: '',
    refreshToken: '',
    tokenType: 'Bearer',
    user: null
  }),
  getters: {
    isAuthenticated: (state) => Boolean(state.accessToken),
    displayName: (state) => state.user?.nickname || state.user?.username || ''
  },
  actions: {
    syncFromStorage(): void {
      this.accessToken = getAccessToken();
      this.refreshToken = getRefreshToken();
      this.tokenType = getTokenType();
      this.user = parseUserProfile(getStoredUserJson());
    },
    setSession(payload: LoginVo): void {
      persistAuthSession(payload);
      this.accessToken = payload.accessToken;
      this.refreshToken = payload.refreshToken;
      this.tokenType = payload.tokenType;
      this.user = payload.user;
    },
    clearSession(): void {
      clearAuthSession();
      this.accessToken = '';
      this.refreshToken = '';
      this.tokenType = 'Bearer';
      this.user = null;
    },
    async loginByPassword(payload: LoginRequest): Promise<void> {
      const session = await authApi.login(payload);
      this.setSession(session);
    },
    async fetchCurrentUser(): Promise<void> {
      const profile = await authApi.me();
      setStoredUserProfile(profile);
      this.user = profile;
    },
    async refreshByToken(refreshToken: string): Promise<void> {
      const session = await authApi.refresh({ refreshToken });
      this.setSession(session);
    },
    async logout(): Promise<void> {
      try {
        if (this.accessToken) {
          await authApi.logout();
        }
      } finally {
        this.clearSession();
      }
    }
  }
});
