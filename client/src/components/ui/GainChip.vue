<script setup lang="ts">
import { computed } from 'vue'
import { fmt } from '@/composables/useFormat'

const props = withDefaults(
  defineProps<{
    value: number | null
    pct?: number | null
    cur?: string
    compact?: boolean
    stacked?: boolean
  }>(),
  {
    pct: null,
    cur: 'BRL',
    compact: false,
    stacked: false,
  },
)

const dir = computed(() => {
  if (props.value == null) return 'empty'
  if (props.value > 0.0001) return 'up'
  if (props.value < -0.0001) return 'down'
  return 'flat'
})
</script>

<template>
  <span v-if="value == null" data-testid="gain-empty" class="gl-empty">—</span>
  <span v-else data-testid="gain" class="gl" :class="[`gl-${dir}`, { 'gl-stacked': stacked }]">
    <span>{{ fmt.moneySigned(value, cur, { compact }) }}</span>
    <span v-if="pct != null" data-testid="gain-percentage" class="gl-pct">{{
      fmt.pctSigned(pct)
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
