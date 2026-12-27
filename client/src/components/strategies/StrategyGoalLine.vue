<script setup lang="ts">
import { fmt } from '@/composables/useFormat'
import { goalBarClass, goalBarValue, goalTypeLabel } from '@/utils/goalList'
import type { GoalListEntry } from '@/types'

defineProps<{ goal: GoalListEntry }>()
</script>

<template>
  <span
    class="is-flex is-justify-content-space-between is-gap-2 is-size-7 mt-2 mb-1"
    data-testid="rail-goal"
  >
    <span>{{ goalTypeLabel(goal.type) }}</span>
    <span class="has-text-weight-semibold">{{ fmt.quantity(goal.percentage) }}%</span>
  </span>
  <progress
    class="progress rail-progress mb-1"
    :class="goalBarClass(goal.status)"
    max="100"
    :value="goalBarValue(goal.percentage)"
  />
</template>

<style scoped>
.progress.rail-progress {
  height: 6px;
}
</style>
