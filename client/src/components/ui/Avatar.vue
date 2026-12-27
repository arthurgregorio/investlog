<script setup lang="ts">
withDefaults(defineProps<{ initials?: string; color?: string }>(), {
  initials: 'RT',
  color: 'var(--primary)',
})
</script>

<template>
  <div data-testid="avatar" class="avatar" :style="{ background: color }">{{ initials }}</div>
</template>
