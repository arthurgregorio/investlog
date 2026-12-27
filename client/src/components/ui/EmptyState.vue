<script setup lang="ts">
import type { MdiIconName } from './mdiIcons'

defineProps<{ icon?: MdiIconName; title: string; text?: string }>()
</script>

<template>
  <div data-testid="empty-state" class="empty">
    <div v-if="icon" data-testid="empty-state-icon" class="empty-icon">
      <b-icon :icon="icon" size="is-medium" />
    </div>
    <div data-testid="empty-state-title" class="empty-title">{{ title }}</div>
    <div v-if="text" data-testid="empty-state-text" class="empty-text">{{ text }}</div>
    <slot name="action" />
  </div>
</template>

<style scoped>
.empty-icon {
  width: 54px;
  height: 54px;
  border-radius: 14px;
  background: var(--surface-2);
  color: var(--text-muted);
  display: grid;
  place-items: center;
}

.empty-title {
  font-size: 16px;
  font-weight: 700;
}

.empty-text {
  font-size: 13.5px;
  color: var(--text-2);
  max-width: 340px;
  line-height: 1.5;
}
</style>
