import { defineStore } from 'pinia';
import type { ClauseSearchRequest, ClauseVo } from '@/api/contracts';
import { clausesApi } from '@/api/modules/clauses-api';
import { useAppStore } from '@/store/modules/app';

interface ClausesState {
  list: ClauseVo[];
  selectedClause: ClauseVo | null;
  loading: boolean;
}

export const useClausesStore = defineStore('clauses', {
  state: (): ClausesState => ({
    list: [],
    selectedClause: null,
    loading: false
  }),
  getters: {
    clauseCount: (state) => state.list.length
  },
  actions: {
    async searchClauses(payload: ClauseSearchRequest): Promise<void> {
      this.loading = true;
      try {
        this.list = await clausesApi.search(payload);
      } catch (error) {
        const appStore = useAppStore();
        const message = error instanceof Error ? error.message : '条款检索失败';
        appStore.setGlobalError(message);
        throw error;
      } finally {
        this.loading = false;
      }
    },
    async fetchClauseById(id: number): Promise<void> {
      this.loading = true;
      try {
        this.selectedClause = await clausesApi.getById(id);
      } catch (error) {
        const appStore = useAppStore();
        const message = error instanceof Error ? error.message : '条款获取失败';
        appStore.setGlobalError(message);
        throw error;
      } finally {
        this.loading = false;
      }
    },
    clearSelection(): void {
      this.selectedClause = null;
    }
  }
});
