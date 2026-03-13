<template>
  <div class="page-wrap">
    <AppPageHeader
      title="条款问答模块"
      description="输入问题关键词检索相关条款，或按条款 ID 快速定位单条内容。"
    />

    <div class="grid-two">
      <AppCard>
        <el-form ref="searchFormRef" :model="searchForm" :rules="searchRules" label-position="top">
          <el-form-item label="问题关键词" prop="question">
            <el-input v-model="searchForm.question" placeholder="例如：食品安全抽检频次要求" clearable />
          </el-form-item>
          <el-button type="primary" :loading="clausesStore.loading" @click="onSearch">检索条款</el-button>
        </el-form>
      </AppCard>

      <AppCard>
        <el-form :model="idForm" label-position="top">
          <el-form-item label="条款 ID">
            <el-input-number v-model="idForm.clauseId" :min="1" :step="1" controls-position="right" />
          </el-form-item>
          <el-button type="primary" plain :loading="clausesStore.loading" @click="onQueryById">
            按 ID 查询
          </el-button>
          <el-button text @click="clausesStore.clearSelection">清空选中</el-button>
        </el-form>
      </AppCard>
    </div>

    <AppCard class="result-card">
      <template v-if="clausesStore.clauseCount > 0">
        <el-table :data="clausesStore.list" stripe>
          <el-table-column prop="id" label="ID" width="90" />
          <el-table-column prop="title" label="标题" min-width="220" />
          <el-table-column prop="content" label="条款内容" min-width="300" show-overflow-tooltip />
        </el-table>
      </template>
      <el-empty v-else description="暂无检索结果" />
    </AppCard>

    <AppCard v-if="clausesStore.selectedClause" class="result-card">
      <h3 class="card-title">当前条款</h3>
      <p><strong>ID：</strong>{{ clausesStore.selectedClause.id }}</p>
      <p><strong>标题：</strong>{{ clausesStore.selectedClause.title }}</p>
      <p class="content-line"><strong>内容：</strong>{{ clausesStore.selectedClause.content }}</p>
    </AppCard>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue';
import { ElMessage, type FormInstance, type FormRules } from 'element-plus';
import { useClausesStore } from '@/store/modules/clauses';

const clausesStore = useClausesStore();
const searchFormRef = ref<FormInstance>();

const searchForm = reactive({
  question: ''
});

const idForm = reactive<{ clauseId: number | undefined }>({
  clauseId: undefined
});

const searchRules: FormRules<{ question: string }> = {
  question: [{ required: true, message: '请输入问题关键词', trigger: 'blur' }]
};

async function onSearch(): Promise<void> {
  const form = searchFormRef.value;
  if (!form) {
    return;
  }

  const isValid = await form.validate().catch(() => false);
  if (!isValid) {
    return;
  }

  await clausesStore.searchClauses({ question: searchForm.question.trim() });
}

async function onQueryById(): Promise<void> {
  if (!idForm.clauseId) {
    ElMessage.warning('请输入有效条款 ID');
    return;
  }

  await clausesStore.fetchClauseById(idForm.clauseId);
}
</script>

<style scoped lang="scss">
.page-wrap {
  display: grid;
  gap: 16px;
  animation: fade-slide-in 240ms ease;
}

.grid-two {
  display: grid;
  gap: 16px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.result-card {
  margin-top: 4px;
}

.card-title {
  margin-bottom: 12px;
}

.content-line {
  margin-top: 8px;
  line-height: 1.7;
}

@keyframes fade-slide-in {
  from {
    opacity: 0;
    transform: translateY(8px);
  }

  to {
    opacity: 1;
    transform: translateY(0);
  }
}

@media (max-width: 960px) {
  .grid-two {
    grid-template-columns: 1fr;
  }
}
</style>
