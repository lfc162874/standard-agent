<template>
  <section class="page-header">
    <div>
      <h2>{{ title }}</h2>
      <p>{{ description }}</p>
    </div>
    <div class="page-header-actions">
      <slot name="actions" />
    </div>
  </section>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    title: string;
    description: string;
  }>(),
  {
    description: ''
  }
);

defineOptions({
  name: 'AppPageHeader'
});
</script>

<style scoped lang="scss">
.page-header {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;

  h2 {
    font-size: 24px;
    color: var(--color-text-primary);
  }

  p {
    margin-top: 8px;
    color: var(--color-text-secondary);
    max-width: 680px;
  }
}

.page-header-actions {
  flex-shrink: 0;
}

@media (max-width: 768px) {
  .page-header {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
