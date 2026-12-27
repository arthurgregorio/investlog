<script setup lang="ts">
import { computed } from 'vue'
import { fmt } from '@/composables/useFormat'
import { useIsPhone } from '@/composables/useIsPhone'
import { goalBarClass, goalBarValue, goalTypeLabel } from '@/utils/goalList'
import { holdingCountLabel } from '@/utils/allocationLabels'
import { strategyColor } from '@/utils/strategyColor'
import type { GoalListEntry, Strategy } from '@/types'

const props = withDefaults(
  defineProps<{ strategies: Strategy[]; selectedId: string | null; goals?: GoalListEntry[] }>(),
  { goals: () => [] },
)
const emit = defineEmits<{ select: [strategyId: string] }>()

const isPhone = useIsPhone()

const options = computed(() => {
  const goals = new Map(props.goals.map((goal) => [goal.strategyId, goal]))
  return props.strategies.map((strategy, index) => ({
    strategy,
    color: strategyColor(strategy, index),
    goal: goals.get(strategy.id),
  }))
})

const selectedOption = computed(() =>
  options.value.find((option) => option.strategy.id === props.selectedId),
)
</script>

<template>
  <b-dropdown v-if="isPhone" aria-role="list" expanded class="phone-dropdown">
    <template #trigger>
      <b-button
        expanded
        class="strategy-select touch-target"
        icon-right="menu-down"
        :aria-label="`Estratégia: ${selectedOption?.strategy.name ?? ''}`"
        data-testid="strategy-select"
      >
        <span v-if="selectedOption" class="is-flex is-align-items-center is-gap-1">
          <span class="rail-dot" :style="{ background: selectedOption.color }" />
          <span class="strategy-select-name">{{ selectedOption.strategy.name }}</span>
        </span>
      </b-button>
    </template>

    <b-dropdown-item
      v-for="{ strategy, color } in options"
      :key="strategy.id"
      aria-role="listitem"
      :class="{ 'has-text-weight-bold has-text-primary': strategy.id === selectedId }"
      :data-testid="`strategy-option-${strategy.id}`"
      @click="emit('select', strategy.id)"
    >
      <span class="is-flex is-align-items-center is-gap-1">
        <span class="rail-dot" :style="{ background: color }" />
        {{ strategy.name }}
        <span class="is-size-7 has-text-muted">{{ strategy.holdingCount }}</span>
      </span>
    </b-dropdown-item>
  </b-dropdown>

  <aside v-else class="card filter-rail mb-0">
    <div class="is-flex is-justify-content-space-between is-align-items-center px-4 py-3">
      <h2 class="is-flex is-align-items-center is-gap-1 has-text-weight-bold">Estratégias</h2>
    </div>
    <fieldset class="rail-group">
      <legend class="is-sr-only">Estratégia</legend>
      <p class="rail-title" aria-hidden="true">Estratégia</p>
      <label
        v-for="{ strategy, color, goal } in options"
        :key="strategy.id"
        class="rail-option is-align-items-flex-start mb-1"
        :class="{ 'is-selected': selectedId === strategy.id }"
      >
        <input
          class="mt-1"
          type="radio"
          name="strategy"
          :value="strategy.id"
          :checked="selectedId === strategy.id"
          :data-testid="`strategy-${strategy.id}`"
          @change="emit('select', strategy.id)"
        />
        <span class="rail-dot mt-2" :style="{ background: color }" />
        <span class="rail-label">
          <span class="is-block">{{ strategy.name }}</span>
          <span class="is-block is-size-7 has-text-muted" data-testid="rail-holdings">{{
            holdingCountLabel(strategy.holdingCount)
          }}</span>
          <template v-if="goal">
            <span
              class="is-flex is-justify-content-space-between is-gap-2 is-size-7 mt-2 mb-1"
              data-testid="rail-goal"
            >
              <span>{{ goalTypeLabel(goal.type) }}</span>
              <span class="has-text-weight-semibold">{{ fmt.qty(goal.percentage) }}%</span>
            </span>
            <progress
              class="progress rail-progress mb-1"
              :class="goalBarClass(goal.status)"
              max="100"
              :value="goalBarValue(goal.percentage)"
            />
          </template>
        </span>
      </label>
    </fieldset>
  </aside>
</template>

<style scoped>
.strategy-select {
  justify-content: space-between;
}

.strategy-select :deep(> span:not(.icon)) {
  min-width: 0;
}

.strategy-select-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
