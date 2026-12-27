<script setup lang="ts">
defineProps<{ compact?: boolean }>()
</script>

<template>
  <b-icon
    icon="snowflake"
    type="is-info-on-scheme"
    :size="compact ? 'is-small' : undefined"
    :custom-size="compact ? undefined : 'mdi-18px'"
    :class="{ 'ticker-badge frozen-badge': !compact }"
    role="img"
    title="Congelado"
    aria-label="Congelado"
    data-testid="frozen-tag"
  />
</template>

<style scoped>
.ticker-badge.frozen-badge {
  width: 36px;
  height: 36px;
}
</style>
