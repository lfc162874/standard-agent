<template>
  <div class="page-wrap">
    <AppPageHeader
      title="标准草案生成"
      description="填写草案主题与背景说明，系统将输出结构化草案内容。"
    />

    <AppCard>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <el-form-item label="草案主题" prop="topic">
          <el-input v-model="form.topic" placeholder="例如：企业质量管理标准" clearable />
        </el-form-item>
        <el-form-item label="背景说明" prop="background">
          <el-input
            v-model="form.background"
            type="textarea"
            :rows="6"
            placeholder="请输入行业背景、适用范围、执行要求等信息"
            resize="vertical"
          />
        </el-form-item>
        <el-button type="primary" :loading="standardsStore.loadingDraft" @click="onGenerateDraft">
          生成草案
        </el-button>
      </el-form>
    </AppCard>

    <AppCard v-if="standardsStore.hasDraftResult">
      <h3 class="card-title">{{ standardsStore.draftResult?.title }}</h3>
      <p class="content-line">{{ standardsStore.draftResult?.draftContent }}</p>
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
  topic: '',
  background: ''
});

const rules: FormRules = {
  topic: [{ required: true, message: '请输入草案主题', trigger: 'blur' }],
  background: [{ required: true, message: '请输入背景说明', trigger: 'blur' }]
};

async function onGenerateDraft(): Promise<void> {
  const formInstance = formRef.value;
  if (!formInstance) {
    return;
  }

  const isValid = await formInstance.validate().catch(() => false);
  if (!isValid) {
    return;
  }

  await standardsStore.generateDraft({
    topic: form.topic.trim(),
    background: form.background.trim()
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
