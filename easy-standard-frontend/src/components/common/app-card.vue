<template>
  <el-card class="app-card" shadow="never">
    <slot />
  </el-card>
</template>

<script setup lang="ts">
defineOptions({
  name: 'AppCard'
});
</script>

<style scoped>
.app-card {
  border-radius: 14px;
  border: 1px solid var(--color-border);
  background: rgba(255, 255, 255, 0.92);
  box-shadow: var(--shadow-card);
}
</style>
