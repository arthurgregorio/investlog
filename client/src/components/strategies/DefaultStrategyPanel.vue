<script setup lang="ts">
import { computed, watch, useId } from 'vue'
import ClassHoldingIdentity from '@/components/strategies/ClassHoldingIdentity.vue'
import { strategiesApi } from '@/api/strategies'
import { useLazyResource } from '@/composables/useLazyResource'
import { holdingCountLabel } from '@/utils/allocationLabels'
import { useIsPhone } from '@/composables/useIsPhone'
import type { ClassHolding, Strategy } from '@/types'
import LoadError from '@/components/ui/LoadError.vue'
import { FAILURE_SHOWN_ON_SCREEN } from '@/api/errorDisplay'

const fieldId = useId()
const isPhone = useIsPhone()

const props = defineProps<{ strategy: Strategy }>()
const emit = defineEmits<{ distribute: [classId: string] }>()

const undefinedClass = computed(() => props.strategy.classes[0])

const {
  data: holdings,
  loading,
  error,
  refresh,
  reset,
} = useLazyResource<ClassHolding[]>(
  () => strategiesApi.findClassHoldings(undefinedClass.value!.id, FAILURE_SHOWN_ON_SCREEN),
  () => [],
)

watch(
  () => props.strategy,
  (strategy, previous) => {
    if (strategy.id !== previous?.id) reset()
    if (undefinedClass.value) return refresh()
  },
  { immediate: true },
)
</script>

<template>
  <div>
    <div class="card-body is-flex is-flex-wrap-wrap is-align-items-flex-end is-gap-3">
      <b-field :label-for="`${fieldId}-nome-da-estrategia`" label="Nome da estratégia" class="mb-0">
        <b-input
          :id="`${fieldId}-nome-da-estrategia`"
          :compat-fallthrough="false"
          :model-value="strategy.name"
          disabled
        />
      </b-field>
    </div>
    <div
      v-if="undefinedClass"
      class="card-body pt-0 is-flex is-flex-wrap-wrap is-align-items-center is-justify-content-space-between is-gap-3"
    >
      <div class="is-flex is-align-items-center is-gap-2">
        <span class="wref-dot has-background-grey-light" />
        <div>
          <div class="chart-title">{{ undefinedClass.name }}</div>
          <div class="sub-caption">
            Sem meta · {{ holdingCountLabel(undefinedClass.holdingCount) }}
          </div>
        </div>
      </div>
      <b-button
        type="is-primary"
        icon-left="swap-horizontal"
        :disabled="!!error || holdings.length === 0"
        data-testid="distribute-holdings"
        @click="emit('distribute', undefinedClass.id)"
      >
        Distribuir investimentos
      </b-button>
    </div>
    <div class="table-wrap is-relative">
      <b-loading :is-full-page="false" :model-value="loading" />
      <LoadError v-if="error" @retry="refresh" />
      <p
        v-else-if="!loading && holdings.length === 0"
        class="card-body has-text-muted"
        data-testid="undefined-empty"
      >
        Todos os investimentos já estão em uma estratégia.
      </p>
      <div v-else class="table-scroll">
        <table data-testid="data-table" class="inv-table" :class="{ 'phone-table': isPhone }">
          <thead v-if="!isPhone">
            <tr>
              <th>Investimento</th>
              <th>Carteira · tipo</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="holding in holdings"
              :key="holding.id"
              class="inv-row"
              :class="{ 'is-frozen': holding.frozen }"
              data-testid="undefined-holding"
            >
              <ClassHoldingIdentity :holding="holding" :compact="isPhone" />
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>
