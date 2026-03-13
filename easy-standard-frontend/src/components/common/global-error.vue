<template>
  <el-alert
    class="global-error"
    title="页面出现异常"
    type="error"
    :description="`${message} (${timestamp})`"
    show-icon
    :closable="false"
  >
    <template #default>
      <el-button text type="primary" @click="$emit('retry')">我知道了</el-button>
    </template>
  </el-alert>
</template>

<script setup lang="ts">
defineProps<{
  message: string;
  timestamp: string;
}>();

defineEmits<{
  retry: [];
}>();

defineOptions({
  name: 'GlobalError'
});
</script>

<style scoped>
.global-error {
  margin-bottom: 16px;
}
</style>
