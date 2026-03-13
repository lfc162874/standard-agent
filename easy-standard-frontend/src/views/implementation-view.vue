<template>
  <div class="page-wrap">
    <AppPageHeader
      title="实施建议生成"
      description="输入标准草案正文，生成可执行的企业实施建议。"
    />

    <AppCard>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="草案正文" prop="draftContent">
          <el-input
            v-model="form.draftContent"
            type="textarea"
            :rows="8"
            placeholder="请输入草案正文内容"
            resize="vertical"
          />
        </el-form-item>
        <el-button type="primary" :loading="implementationStore.loading" @click="onGenerateSuggestion">
          生成建议
        </el-button>
      </el-form>
    </AppCard>

    <AppCard v-if="implementationStore.hasResult">
      <h3 class="card-title">实施建议</h3>
      <p class="content-line">{{ implementationStore.result?.suggestion }}</p>
    </AppCard>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue';
import type { FormInstance, FormRules } from 'element-plus';
import { useImplementationStore } from '@/store/modules/implementation';

const implementationStore = useImplementationStore();
const formRef = ref<FormInstance>();

const form = reactive({
  draftContent: ''
});

const rules: FormRules = {
  draftContent: [{ required: true, message: '请输入草案正文', trigger: 'blur' }]
};

async function onGenerateSuggestion(): Promise<void> {
  const formInstance = formRef.value;
  if (!formInstance) {
    return;
  }

  const isValid = await formInstance.validate().catch(() => false);
  if (!isValid) {
    return;
  }

  await implementationStore.generateSuggestion({
    draftContent: form.draftContent.trim()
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

.content-line {
  white-space: pre-wrap;
  line-height: 1.75;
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
