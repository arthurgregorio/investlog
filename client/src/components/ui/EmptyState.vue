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
