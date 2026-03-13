import { defineStore } from 'pinia';
import type { ImplementationRequest, ImplementationVo } from '@/api/contracts';
import { implementationApi } from '@/api/modules/implementation-api';
import { useAppStore } from '@/store/modules/app';

interface ImplementationState {
  result: ImplementationVo | null;
  loading: boolean;
}

export const useImplementationStore = defineStore('implementation', {
  state: (): ImplementationState => ({
    result: null,
    loading: false
  }),
  getters: {
    hasResult: (state) => state.result !== null
  },
  actions: {
    async generateSuggestion(payload: ImplementationRequest): Promise<void> {
      this.loading = true;
      try {
        this.result = await implementationApi.generate(payload);
      } catch (error) {
        const appStore = useAppStore();
        const message = error instanceof Error ? error.message : '实施建议生成失败';
        appStore.setGlobalError(message);
        throw error;
      } finally {
        this.loading = false;
      }
    }
  }
});
