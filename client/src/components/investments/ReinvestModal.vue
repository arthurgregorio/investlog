<script setup lang="ts">
import { onMounted, useId } from 'vue'
import AmountWithAll from '@/components/ui/AmountWithAll.vue'
import AppModal from '@/components/ui/AppModal.vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import DateInput from '@/components/ui/DateInput.vue'
import ReinvestDestinationSelect from '@/components/investments/ReinvestDestinationSelect.vue'
import { useReinvestForm } from '@/composables/useReinvestForm'
import { holdingDisplayName } from '@/utils/sortHoldingsByDisplayName'
import { nameWithMaturity } from '@/utils/maturity'
import { fmt } from '@/composables/useFormat'
import type { HoldingRow } from '@/types'

const fieldId = useId()

const props = defineProps<{
  walletId: string
  preselectedHoldingId?: string
}>()

const emit = defineEmits<{ reinvested: []; close: [] }>()

const {
  sources,
  loading,
  sourceId,
  destinationId,
  date,
  quantity,
  unitPrice,
  amount,
  fees,
  taxes,
  wholePosition,
  submitting,
  error,
  source,
  destination,
  isFundSource,
  currency,
  availableAmount,
  destinationGroups,
  destinationUnpriced,
  grossAmount,
  netAmount,
  destinationQuantity,
  exceedsRemaining,
  costsExceedGross,
  valid,
  load,
  submit,
} = useReinvestForm(() => {
  emit('reinvested')
  emit('close')
})

function availableLabel(holding: HoldingRow): string {
  return holding.quantity != null
    ? `${fmt.quantity(holding.quantity)} disponíveis`
    : fmt.money(holding.currentValue ?? holding.costBasis, holding.walletCurrency)
}

onMounted(() => load(props.walletId, props.preselectedHoldingId))
</script>

<template>
  <AppModal
    :dismissible="!submitting"
    title="Reinvestir"
    subtitle="Venda parte ou toda a posição e reinvista o valor líquido em outro investimento da mesma moeda."
    wide
    submit-label="Reinvestir"
    submit-icon="autorenew"
    submit-type="is-primary"
    :submitting="submitting"
    :submit-disabled="!valid"
    @close="emit('close')"
    @submit="submit"
  >
    <b-loading :is-full-page="false" :model-value="loading" />
    <b-message v-if="error" type="is-danger" size="is-small" data-testid="reinvest-error">
      {{ error }}
    </b-message>

    <b-field :label-for="`${fieldId}-investimento-de-origem`" label="Investimento de origem">
      <b-select
        :id="`${fieldId}-investimento-de-origem`"
        :compat-fallthrough="false"
        :model-value="sourceId || null"
        placeholder="Selecione o investimento"
        expanded
        data-testid="reinvest-source"
        @update:model-value="(id: string) => (sourceId = id)"
      >
        <option v-for="holding in sources" :key="holding.id" :value="holding.id">
          {{ nameWithMaturity(holdingDisplayName(holding), holding) }} ·
          {{ availableLabel(holding) }}
        </option>
      </b-select>
    </b-field>

    <ReinvestDestinationSelect
      v-model="destinationId"
      :groups="destinationGroups"
      :currency="currency"
      :disabled="!source"
      :unpriced-destination="destinationUnpriced ? destination : undefined"
    />

    <template v-if="source">
      <b-field :label-for="`${fieldId}-data`" label="Data">
        <DateInput v-model="date" :input-id="`${fieldId}-data`" />
      </b-field>

      <b-field
        v-if="isFundSource"
        :label-for="`${fieldId}-valor-reinvestido`"
        label="Valor reinvestido"
        :type="exceedsRemaining ? 'is-danger' : ''"
        :message="exceedsRemaining ? 'Maior que o valor atual do fundo' : ''"
        grouped
      >
        <AmountWithAll
          :id="`${fieldId}-valor-reinvestido`"
          v-model="amount"
          v-model:all="wholePosition"
          :prefix="fmt.symbol(currency)"
          placeholder="0,00"
          data-testid="reinvest-amount"
          :all-disabled="availableAmount == null"
          all-test-id="reinvest-whole-position"
        />
      </b-field>
      <div v-else class="fixed-grid has-2-cols mb-3">
        <div class="grid">
          <b-field
            :label-for="`${fieldId}-quantidade`"
            class="mb-0"
            label="Quantidade"
            :type="exceedsRemaining ? 'is-danger' : ''"
            :message="exceedsRemaining ? 'Maior que o disponível' : ''"
            grouped
          >
            <AmountWithAll
              :id="`${fieldId}-quantidade`"
              v-model="quantity"
              v-model:all="wholePosition"
              mode="decimal"
              :placeholder="`Até ${fmt.quantity(source.quantity ?? 0)}`"
              data-testid="reinvest-quantity"
              :all-disabled="availableAmount == null"
              all-test-id="reinvest-whole-position"
            />
          </b-field>
          <b-field
            :label-for="`${fieldId}-preco-unitario-de-venda`"
            label="Preço unitário de venda"
          >
            <NumberInput
              :id="`${fieldId}-preco-unitario-de-venda`"
              v-model="unitPrice"
              :mode="source.kind === 'CRYPTO' ? 'decimal' : 'cents'"
              :prefix="fmt.symbol(currency)"
              placeholder="0,00"
              data-testid="reinvest-unit-price"
            />
          </b-field>
        </div>
      </div>

      <div class="fixed-grid has-2-cols mb-3">
        <div class="grid">
          <b-field :label-for="`${fieldId}-taxas`" label="Taxas (opcional)" class="mb-0">
            <NumberInput
              :id="`${fieldId}-taxas`"
              v-model="fees"
              :prefix="fmt.symbol(currency)"
              placeholder="0,00"
            />
          </b-field>
          <b-field :label-for="`${fieldId}-impostos`" label="Impostos (opcional)">
            <NumberInput
              :id="`${fieldId}-impostos`"
              v-model="taxes"
              :prefix="fmt.symbol(currency)"
              placeholder="0,00"
            />
          </b-field>
        </div>
      </div>

      <div class="notification is-size-7 mb-0" data-testid="reinvest-summary">
        <div class="is-flex is-justify-content-space-between">
          <span>Valor bruto</span>
          <strong>{{ fmt.money(grossAmount, currency) }}</strong>
        </div>
        <div class="is-flex is-justify-content-space-between mt-1">
          <span>Valor líquido reinvestido</span>
          <strong :class="{ 'has-text-danger-on-scheme': costsExceedGross }">{{
            fmt.money(netAmount, currency)
          }}</strong>
        </div>
        <p v-if="destination && destinationQuantity != null" class="mt-2">
          Compra de ≈ {{ fmt.quantity(destinationQuantity) }}
          {{ holdingDisplayName(destination) }} a
          {{ fmt.money(Number(destination.currentPrice), currency) }}
        </p>
        <p v-if="costsExceedGross" class="has-text-danger-on-scheme mt-2">
          Taxas e impostos não podem consumir todo o valor reinvestido.
        </p>
      </div>
    </template>
  </AppModal>
</template>
