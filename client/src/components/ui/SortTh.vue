<script setup lang="ts">
import { computed } from 'vue'

const props = withDefaults(
  defineProps<{
    sortKey: string
    activeKey: string | null
    direction: 'asc' | 'desc'
    align?: 'left' | 'right'
  }>(),
  { align: 'right' },
)
const emit = defineEmits<{ toggle: [string] }>()

const isActive = computed(() => props.activeKey === props.sortKey)
const ariaSort = computed(() => {
  if (!isActive.value) return undefined
  return props.direction === 'asc' ? 'ascending' : 'descending'
})
</script>

<template>
  <th
    :class="align === 'right' ? 'c-num has-text-right sort-th' : 'sort-th'"
    :aria-sort="ariaSort"
    @click="emit('toggle', sortKey)"
  >
    <button type="button" class="sort-th-button">
      <span class="sort-th-inner">
        <slot />
        <b-icon
          data-testid="sort-icon"
          :icon="isActive && direction === 'asc' ? 'chevron-up' : 'chevron-down'"
          size="is-small"
          :class="isActive ? 'sort-icon-active' : 'sort-icon-idle'"
        />
      </span>
    </button>
  </th>
</template>

<style scoped>
.sort-th-button {
  padding: 0;
  border: 0;
  background: none;
  font: inherit;
  letter-spacing: inherit;
  text-transform: inherit;
  color: inherit;
  cursor: pointer;
}

.sort-th {
  cursor: pointer;
  user-select: none;
}

.sort-th-inner {
  display: inline-flex;
  align-items: center;
  gap: 3px;
}

.sort-icon-idle {
  opacity: 0.35;
}

.sort-icon-active {
  opacity: 1;
  color: var(--primary);
}
</style>
