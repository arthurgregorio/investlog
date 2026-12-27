<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useToast } from 'buefy'
import Card from '@/components/ui/Card.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import ClassHoldingIdentity from '@/components/strategies/ClassHoldingIdentity.vue'
import { strategiesApi } from '@/api/strategies'
import { useLazyResource } from '@/composables/useLazyResource'
import { reloadWhenPortfolioChanges } from '@/stores/invalidatePortfolio'
import { useStrategiesStore } from '@/stores/strategies'
import { fmt } from '@/composables/useFormat'
import { useIsPhone } from '@/composables/useIsPhone'
import {
  blankShare,
  holdingTargetsValid,
  typedSum,
  type PercentageDraft,
} from '@/utils/strategyTargets'
import type { ClassHolding, StrategyClass } from '@/types'
import LoadError from '@/components/ui/LoadError.vue'
import { FAILURE_SHOWN_ON_SCREEN } from '@/api/errorDisplay'

const props = defineProps<{ strategyClass: StrategyClass }>()

const toast = useToast()
const strategiesStore = useStrategiesStore()
const isPhone = useIsPhone()

const {
  data: holdings,
  loading,
  error,
  load,
  refresh,
  set: setHoldings,
  reset,
} = useLazyResource<ClassHolding[]>(
  () => strategiesApi.findClassHoldings(props.strategyClass.id, FAILURE_SHOWN_ON_SCREEN),
  () => [],
)
const targets = ref<Record<string, PercentageDraft>>({})
const saving = ref(false)

function resetDraft() {
  targets.value = Object.fromEntries(
    holdings.value.map((holding) => [holding.id, holding.targetPercentage ?? '']),
  )
}

function isEdited(holding: ClassHolding) {
  return (targets.value[holding.id] ?? '') !== (holding.targetPercentage ?? '')
}

watch(holdings, (_reloaded, previous) => {
  const edited = previous.filter(isEdited).map((holding) => [holding.id, targets.value[holding.id]])
  resetDraft()
  Object.assign(targets.value, Object.fromEntries(edited))
})

watch(
  () => props.strategyClass.id,
  () => {
    reset()
    return load()
  },
  { immediate: true },
)

const drafts = computed(() => holdings.value.map((holding) => targets.value[holding.id] ?? ''))
const typed = computed(() => typedSum(drafts.value))
const share = computed(() => blankShare(drafts.value))
const blankCount = computed(() => drafts.value.filter((target) => target === '').length)
const valid = computed(() => holdingTargetsValid(drafts.value))
const hasHoldings = computed(() => holdings.value.length > 0)
const dirty = computed(() => holdings.value.some(isEdited))
const classTarget = computed(() => props.strategyClass.targetPercentage ?? 0)

reloadWhenPortfolioChanges(() => {
  if (!dirty.value) return refresh()
})

const typedLabel = computed(() => {
  const typedText = `Digitado: ${fmt.percentage(typed.value)}`
  if (typed.value > 100) return `${typedText} · passa ${fmt.percentage(typed.value - 100)}`
  if (blankCount.value === 0) return typedText
  return `${typedText} · ${blankCount.value} em branco dividem ${fmt.percentage(100 - typed.value)}`
})

function effectiveTarget(holding: ClassHolding): number {
  const target = targets.value[holding.id] ?? ''
  return target === '' ? (share.value ?? 0) : Number(target)
}

function strategyShare(holding: ClassHolding): number {
  return (effectiveTarget(holding) * classTarget.value) / 100
}

async function save() {
  if (!valid.value || !dirty.value) return
  saving.value = true
  const classId = props.strategyClass.id
  try {
    const saved = await strategiesStore.saveTargets(
      classId,
      holdings.value.map((holding) => {
        const target = targets.value[holding.id] ?? ''
        return {
          kind: holding.kind,
          holdingId: holding.id,
          targetPercentage: target === '' ? null : Number(target),
        }
      }),
    )
    if (classId === props.strategyClass.id) {
      setHoldings(saved)
      resetDraft()
    }
    toast.open({ message: 'Metas dos investimentos salvas.', type: 'is-success' })
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <Card class="table-card" data-testid="class-holding-targets">
    <div class="card-body is-flex is-flex-direction-column is-gap-2">
      <div
        class="is-flex is-flex-wrap-wrap is-align-items-center is-justify-content-space-between is-gap-3"
      >
        <div>
          <div class="chart-title">Metas dos investimentos · {{ strategyClass.name }}</div>
          <div data-testid="sub-caption" class="sub-caption">
            Meta da classe: {{ fmt.percentage(classTarget) }} da estratégia<template
              v-if="hasHoldings"
            >
              · {{ holdings.length - blankCount }} de {{ holdings.length }} com meta
              digitada</template
            >
          </div>
        </div>
        <b-tag
          v-if="hasHoldings"
          :type="valid ? 'is-success is-light' : 'is-danger is-light'"
          :icon="valid ? 'check' : 'alert-circle-outline'"
          data-testid="holding-targets-sum"
        >
          {{ typedLabel }}
        </b-tag>
      </div>
      <progress
        v-if="hasHoldings"
        class="progress is-small mb-0"
        :class="valid ? 'is-success' : 'is-danger'"
        max="100"
        :value="Math.min(typed, 100)"
      />
      <p
        v-else-if="!loading && !error"
        class="is-size-7 has-text-muted mb-0"
        data-testid="class-holdings-empty"
      >
        Nenhum investimento nesta classe ainda. Distribua investimentos de Sem estratégia para
        definir as metas deles aqui.
      </p>
    </div>

    <LoadError v-if="error" @retry="refresh" />
    <div v-if="loading || hasHoldings" class="table-wrap is-relative">
      <b-loading :is-full-page="false" :model-value="loading" />
      <div class="table-scroll">
        <table data-testid="data-table" class="inv-table" :class="{ 'phone-table': isPhone }">
          <thead v-if="!isPhone">
            <tr>
              <th>Investimento</th>
              <th>Carteira · tipo</th>
              <th class="c-num has-text-right">Meta digitada</th>
              <th class="c-num has-text-right">Meta na classe</th>
              <th class="c-num has-text-right">Meta na estratégia</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="holding in holdings"
              :key="holding.id"
              class="inv-row"
              :class="{ 'is-frozen': holding.frozen }"
              data-testid="holding-target-row"
            >
              <ClassHoldingIdentity :holding="holding" :compact="isPhone">
                <div class="t-name phone-wrap">
                  Na classe {{ fmt.percentage(effectiveTarget(holding)) }}
                  <template v-if="targets[holding.id] === ''">do restante</template>
                </div>
                <div class="t-name phone-wrap">
                  Na estratégia {{ fmt.percentage(strategyShare(holding)) }}
                </div>
              </ClassHoldingIdentity>
              <td class="c-num has-text-right" :class="{ 'phone-figures': isPhone }">
                <div v-if="isPhone" class="t-name mb-1">Meta digitada</div>
                <b-field class="target-field ml-auto mb-0" addons>
                  <NumberInput
                    v-model="targets[holding.id]"
                    size="is-small"
                    expanded
                    custom-class="has-text-right"
                    :placeholder="fmt.decimal(share ?? 0)"
                    :aria-label="`Meta de ${holding.ticker ?? holding.name}`"
                    data-testid="holding-target"
                  />
                  <p class="control"><span class="button is-static is-small">%</span></p>
                </b-field>
              </td>
              <template v-if="!isPhone">
                <td class="c-num has-text-right has-text-weight-semibold">
                  <template v-if="targets[holding.id] === ''">
                    <span class="has-text-muted">{{
                      fmt.percentage(effectiveTarget(holding))
                    }}</span>
                    <div class="is-size-7 has-text-muted">do restante</div>
                  </template>
                  <template v-else>{{ fmt.percentage(effectiveTarget(holding)) }}</template>
                </td>
                <td class="c-num has-text-right">
                  {{ fmt.percentage(strategyShare(holding)) }}
                </td>
              </template>
            </tr>
          </tbody>
        </table>
      </div>
    </div>

    <div v-if="hasHoldings" class="card-body is-flex is-flex-direction-column is-gap-3">
      <b-message v-if="!valid" type="is-danger" class="mb-0" data-testid="holding-targets-error">
        {{
          typed > 100
            ? 'As metas digitadas passam de 100% da classe.'
            : 'Quando todos os investimentos têm meta, elas precisam somar 100% da classe.'
        }}
      </b-message>
      <div class="is-flex is-justify-content-flex-end is-gap-2">
        <b-button
          type="is-danger"
          outlined
          :disabled="!dirty || saving"
          data-testid="discard-targets"
          @click="resetDraft"
        >
          Descartar alterações
        </b-button>
        <b-button
          type="is-success"
          icon-left="check"
          :disabled="!dirty || !valid"
          :loading="saving"
          data-testid="save-targets"
          @click="save"
        >
          Salvar metas
        </b-button>
      </div>
    </div>
  </Card>
</template>
