<script setup lang="ts">
withDefaults(defineProps<{ initials?: string; color?: string }>(), {
  initials: 'RT',
  color: 'var(--primary)',
})
</script>

<template>
  <div data-testid="avatar" class="avatar" :style="{ background: color }">{{ initials }}</div>
</template>

<style scoped>
.avatar {
  width: 36px;
  height: 36px;
  border-radius: 10px;
  display: grid;
  place-items: center;
  color: var(--bulma-white);
  font-size: 13px;
  font-weight: 700;
  flex-shrink: 0;
}
</style>
