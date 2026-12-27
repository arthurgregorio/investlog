<script setup lang="ts">
import { computed } from 'vue'
import { fmt } from '@/composables/useFormat'

const props = withDefaults(
  defineProps<{
    value: number | null
    percentage?: number | null
    currency?: string
    compact?: boolean
    stacked?: boolean
  }>(),
  {
    percentage: null,
    currency: 'BRL',
    compact: false,
    stacked: false,
  },
)

const direction = computed(() => {
  if (props.value == null) return 'empty'
  if (props.value > 0.0001) return 'up'
  if (props.value < -0.0001) return 'down'
  return 'flat'
})
</script>

<template>
  <span v-if="value == null" data-testid="gain-empty" class="gl-empty">—</span>
  <span
    v-else
    data-testid="gain"
    class="gl"
    :class="[`gl-${direction}`, { 'gl-stacked': stacked }]"
  >
    <span>{{ fmt.moneySigned(value, currency, { compact }) }}</span>
    <span v-if="percentage != null" data-testid="gain-percentage" class="gl-pct">{{
      fmt.percentageSigned(percentage)
    }}</span>
  </span>
</template>

<style scoped>
.gl-stacked {
  flex-direction: column;
  align-items: flex-end;
  gap: 0;
}

.gl-pct {
  font-weight: 600;
}

.gl-stacked .gl-pct {
  font-size: 11px;
}
</style>
