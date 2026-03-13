<template>
  <div class="page-wrap">
    <AppPageHeader
      title="多标准差异分析"
      description="输入旧版与新版标准文本，输出结构化差异摘要与详细说明。"
    />

    <AppCard>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-row :gutter="16">
          <el-col :md="12" :xs="24">
            <el-form-item label="旧版标准" prop="oldStandard">
              <el-input
                v-model="form.oldStandard"
                type="textarea"
                :rows="8"
                placeholder="请输入旧版标准内容"
                resize="vertical"
              />
            </el-form-item>
          </el-col>
          <el-col :md="12" :xs="24">
            <el-form-item label="新版标准" prop="newStandard">
              <el-input
                v-model="form.newStandard"
                type="textarea"
                :rows="8"
                placeholder="请输入新版标准内容"
                resize="vertical"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-button type="primary" :loading="standardsStore.loadingDiff" @click="onAnalyze">
          开始分析
        </el-button>
      </el-form>
    </AppCard>

    <AppCard v-if="standardsStore.hasDiffResult">
      <h3 class="card-title">差异摘要</h3>
      <p class="content-line">{{ standardsStore.diffResult?.summary }}</p>
      <h3 class="card-title secondary">差异明细</h3>
      <p class="content-line">{{ standardsStore.diffResult?.detail }}</p>
    </AppCard>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue';
import type { FormInstance, FormRules } from 'element-plus';
import { useStandardsStore } from '@/store/modules/standards';

const standardsStore = useStandardsStore();
const formRef = ref<FormInstance>();

const form = reactive({
  oldStandard: '',
  newStandard: ''
});

const rules: FormRules = {
  oldStandard: [{ required: true, message: '请输入旧版标准', trigger: 'blur' }],
  newStandard: [{ required: true, message: '请输入新版标准', trigger: 'blur' }]
};

async function onAnalyze(): Promise<void> {
  const formInstance = formRef.value;
  if (!formInstance) {
    return;
  }

  const isValid = await formInstance.validate().catch(() => false);
  if (!isValid) {
    return;
  }

  await standardsStore.analyzeDiff({
    oldStandard: form.oldStandard.trim(),
    newStandard: form.newStandard.trim()
  });
}
</script>

<style scoped>
.page-wrap {
  display: grid;
  gap: 16px;
  animation: fade-slide-in 240ms ease;
}

.card-title {
  margin-bottom: 12px;
}

.card-title.secondary {
  margin-top: 20px;
}

.content-line {
  line-height: 1.75;
  color: var(--color-text-secondary);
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
</style>
