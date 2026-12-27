<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useToast } from 'buefy'
import GoalChart from '@/components/charts/GoalChart.vue'
import AllocationLegend from '@/components/charts/AllocationLegend.vue'
import GoalModal from '@/components/strategies/GoalModal.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import SegmentedControl from '@/components/ui/SegmentedControl.vue'
import { safeHtml, useConfirmDialog } from '@/composables/useConfirmDialog'
import { fmt } from '@/composables/useFormat'
import { useGoalsStore } from '@/stores/goals'
import { useRatesStore } from '@/stores/rates'
import { crossRate } from '@/utils/crossRate'
import { goalTitle, monthsLabel } from '@/utils/goalLabels'
import { goalCaption, goalTag } from '@/utils/goalProgress'
import {
  goalChartData,
  goalChartNote,
  goalLegend,
  type GoalRange,
  type GoalValueMode,
} from '@/utils/goalSeries'
import type { Strategy, StrategyAllocation } from '@/types'

const props = defineProps<{ strategy: Strategy; allocation: StrategyAllocation | null }>()

const toast = useToast()
const { confirm } = useConfirmDialog()
const goalsStore = useGoalsStore()
const ratesStore = useRatesStore()
const editing = ref(false)
const mode = ref<GoalValueMode>('real')
const range = ref<GoalRange>('recent')

const MODES: { value: GoalValueMode; label: string }[] = [
  { value: 'real', label: 'Reais de hoje' },
  { value: 'nominal', label: 'Nominal' },
]
const RANGES: { value: GoalRange; label: string }[] = [
  { value: 'recent', label: 'Recente' },
  { value: 'target', label: 'Até o objetivo' },
]

const current = computed(() =>
  goalsStore.strategyId === props.strategy.id ? goalsStore.current : null,
)
const detail = computed(() => (current.value?.goal ? current.value : null))
const strategyValue = computed(() => {
  if (detail.value) return detail.value.currentValue
  if (!props.allocation) return null
  const toReais = crossRate(ratesStore.rates, props.allocation.displayCurrency, 'BRL')
  return props.allocation.totalValue * toReais
})

const reserve = computed(() => detail.value?.goal.type === 'EMERGENCY_RESERVE')
const hasInflation = computed(() => !!detail.value?.ipca.lastMonth)
const shownMode = computed<GoalValueMode>(() =>
  reserve.value || !hasInflation.value ? 'real' : mode.value,
)
const tag = computed(() => (detail.value ? goalTag(detail.value) : null))
const chart = computed(() => goalChartData(detail.value!, shownMode.value, range.value))
const formatValue = computed(() =>
  reserve.value
    ? (value: number) => monthsLabel(Math.round(value * 10) / 10)
    : (value: number) => fmt.money(value, 'BRL', { compact: true }),
)

onMounted(() => ratesStore.load())
watch(
  () => props.strategy,
  (strategy) => goalsStore.load(strategy.id),
  { immediate: true },
)

function confirmRemoval() {
  confirm({
    title: 'Remover objetivo',
    message: safeHtml`O objetivo de <b>${props.strategy.name}</b> será removido. O histórico de valores da estratégia continua sendo registrado.`,
    confirmText: 'Remover objetivo',
    onConfirm: async () => {
      await goalsStore.remove(props.strategy.id)
      toast.open({ message: 'Objetivo removido.', type: 'is-success' })
    },
  })
}
</script>

<template>
  <div class="card-body is-relative">
    <b-loading v-if="!current" :is-full-page="false" :model-value="true" />

    <EmptyState
      v-else-if="!detail"
      icon="flag-outline"
      title="Nenhum objetivo definido"
      text="Defina um patrimônio, uma renda mensal ou uma reserva para acompanhar esta estratégia já descontando a inflação."
    >
      <template #action>
        <b-button
          type="is-primary"
          icon-left="flag-plus-outline"
          class="mt-4"
          data-testid="goal-define"
          @click="editing = true"
        >
          Definir objetivo
        </b-button>
      </template>
    </EmptyState>

    <template v-else>
      <div
        class="is-flex is-flex-wrap-wrap is-align-items-flex-start is-justify-content-space-between is-gap-3 mb-4"
      >
        <div>
          <div class="is-flex is-flex-wrap-wrap is-align-items-center is-gap-2">
            <div class="chart-title" data-testid="goal-title">{{ goalTitle(detail.goal) }}</div>
            <span v-if="tag" class="tag is-light" :class="tag.type" data-testid="goal-tag">{{
              tag.label
            }}</span>
          </div>
          <div class="sub-caption" data-testid="goal-caption">
            {{ goalCaption(detail.goal, detail.requiredAmount) }}
          </div>
        </div>
        <div class="is-flex is-flex-wrap-wrap is-align-items-center is-gap-2">
          <SegmentedControl
            v-if="!reserve"
            v-model="range"
            :options="RANGES"
            group-label="Período"
          />
          <SegmentedControl
            v-if="!reserve && hasInflation"
            v-model="mode"
            :options="MODES"
            group-label="Valores"
          />
          <div class="is-flex is-gap-2">
            <b-button
              type="is-primary"
              size="is-small"
              outlined
              icon-left="pencil"
              aria-label="Editar objetivo"
              data-testid="goal-edit"
              @click="editing = true"
            />
            <b-button
              type="is-danger"
              size="is-small"
              outlined
              icon-left="delete"
              aria-label="Remover objetivo"
              data-testid="goal-remove"
              @click="confirmRemoval"
            />
          </div>
        </div>
      </div>

      <GoalChart :series="chart" :format-value="formatValue" />
      <div v-if="!reserve" class="mt-4">
        <AllocationLegend :entries="goalLegend(detail, shownMode)" currency="BRL" />
      </div>
      <p class="sub-caption mt-3" data-testid="goal-note">
        {{ goalChartNote(detail, shownMode) }}
      </p>
    </template>

    <GoalModal
      v-if="editing"
      :strategy="strategy"
      :goal="detail?.goal ?? null"
      :strategy-value="strategyValue"
      @close="editing = false"
    />
  </div>
</template>
