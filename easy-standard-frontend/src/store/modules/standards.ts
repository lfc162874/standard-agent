import { defineStore } from 'pinia';
import type {
  StandardDiffRequest,
  StandardDiffVo,
  StandardDraftRequest,
  StandardDraftVo
} from '@/api/contracts';
import { standardsApi } from '@/api/modules/standards-api';
import { useAppStore } from '@/store/modules/app';

interface StandardsState {
  diffResult: StandardDiffVo | null;
  draftResult: StandardDraftVo | null;
  loadingDiff: boolean;
  loadingDraft: boolean;
}

export const useStandardsStore = defineStore('standards', {
  state: (): StandardsState => ({
    diffResult: null,
    draftResult: null,
    loadingDiff: false,
    loadingDraft: false
  }),
  getters: {
    hasDiffResult: (state) => state.diffResult !== null,
    hasDraftResult: (state) => state.draftResult !== null
  },
  actions: {
    async analyzeDiff(payload: StandardDiffRequest): Promise<void> {
      this.loadingDiff = true;
      try {
        this.diffResult = await standardsApi.diff(payload);
      } catch (error) {
        const appStore = useAppStore();
        const message = error instanceof Error ? error.message : '差异分析失败';
        appStore.setGlobalError(message);
        throw error;
      } finally {
        this.loadingDiff = false;
      }
    },
    async generateDraft(payload: StandardDraftRequest): Promise<void> {
      this.loadingDraft = true;
      try {
        this.draftResult = await standardsApi.draft(payload);
      } catch (error) {
        const appStore = useAppStore();
        const message = error instanceof Error ? error.message : '草案生成失败';
        appStore.setGlobalError(message);
        throw error;
      } finally {
        this.loadingDraft = false;
      }
    }
  }
});
