<script setup lang="ts">
withDefaults(defineProps<{ initials?: string }>(), {
  initials: 'RT',
})
</script>

<template>
  <div data-testid="avatar" class="avatar">{{ initials }}</div>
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
  background: var(--primary);
}
</style>
