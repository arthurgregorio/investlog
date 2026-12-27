<script setup lang="ts">
import { computed, useId } from 'vue'
import type { DestinationGroup } from '@/composables/useReinvestForm'
import { nameWithMaturity } from '@/utils/maturity'
import { holdingDisplayName } from '@/utils/sortHoldingsByDisplayName'
import type { HoldingRow } from '@/types'

const fieldId = useId()

const props = defineProps<{
  groups: DestinationGroup[]
  currency: string
  disabled: boolean
  unpricedDestination?: HoldingRow
}>()

const destinationId = defineModel<string>({ required: true })

const hasNoDestination = computed(() => !props.disabled && props.groups.length === 0)

const unpricedMessage = computed(() =>
  props.unpricedDestination
    ? `${holdingDisplayName(props.unpricedDestination)} não tem preço atual. Defina o preço atual do investimento de destino antes de reinvestir nele.`
    : '',
)
</script>

<template>
  <b-field
    :label-for="`${fieldId}-investimento-de-destino`"
    label="Investimento de destino"
    :type="unpricedDestination ? 'is-danger' : ''"
    :message="unpricedMessage"
  >
    <b-select
      :id="`${fieldId}-investimento-de-destino`"
      :compat-fallthrough="false"
      :model-value="destinationId || null"
      placeholder="Selecione o investimento"
      expanded
      :disabled="disabled"
      data-testid="reinvest-destination"
      @update:model-value="(id: string) => (destinationId = id)"
    >
      <optgroup v-for="group in groups" :key="group.walletName" :label="group.walletName">
        <option v-for="holding in group.holdings" :key="holding.id" :value="holding.id">
          {{ nameWithMaturity(holdingDisplayName(holding), holding) }}
        </option>
      </optgroup>
    </b-select>
  </b-field>
  <b-message
    v-if="hasNoDestination"
    type="is-info"
    size="is-small"
    data-testid="reinvest-no-destination"
  >
    Nenhum outro investimento ativo em carteiras de {{ currency }} para receber o reinvestimento.
  </b-message>
</template>
