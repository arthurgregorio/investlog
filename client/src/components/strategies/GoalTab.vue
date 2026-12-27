<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useToast } from 'buefy'
import GoalModal from '@/components/strategies/GoalModal.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import { safeHtml, useConfirmDialog } from '@/composables/useConfirmDialog'
import { useGoalsStore } from '@/stores/goals'
import { useRatesStore } from '@/stores/rates'
import { crossRate } from '@/utils/crossRate'
import { goalTitle } from '@/utils/goalLabels'
import type { Strategy, StrategyAllocation } from '@/types'

const props = defineProps<{ strategy: Strategy; allocation: StrategyAllocation | null }>()

const toast = useToast()
const { confirm } = useConfirmDialog()
const goalsStore = useGoalsStore()
const ratesStore = useRatesStore()
const editing = ref(false)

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

    <div
      v-else
      class="is-flex is-flex-wrap-wrap is-align-items-flex-start is-justify-content-space-between is-gap-3"
    >
      <div class="chart-title" data-testid="goal-title">{{ goalTitle(detail.goal) }}</div>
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

    <GoalModal
      v-if="editing"
      :strategy="strategy"
      :goal="detail?.goal ?? null"
      :strategy-value="strategyValue"
      @close="editing = false"
    />
  </div>
</template>
