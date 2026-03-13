import { defineStore } from 'pinia';
import { formatDateTime } from '@/utils/format-date';

interface AppState {
  globalError: string | null;
  latestErrorAt: string;
}

export const useAppStore = defineStore('app', {
  state: (): AppState => ({
    globalError: null,
    latestErrorAt: ''
  }),
  getters: {
    hasGlobalError: (state) => Boolean(state.globalError)
  },
  actions: {
    setGlobalError(error: string): void {
      this.globalError = error;
      this.latestErrorAt = formatDateTime(new Date());
    },
    clearGlobalError(): void {
      this.globalError = null;
      this.latestErrorAt = '';
    }
  }
});
