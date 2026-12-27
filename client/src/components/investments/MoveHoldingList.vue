<script setup lang="ts">
import { computed } from 'vue'
import NumberInput from '@/components/ui/NumberInput.vue'
import SelectableHoldingList from '@/components/ui/SelectableHoldingList.vue'
import { fmt } from '@/composables/useFormat'
import {
  exceedsRemaining,
  takesQuantity,
  type MoveQuantity,
} from '@/composables/useMoveHoldingsForm'
import { maturityDateText } from '@/utils/maturity'
import type { HoldingRow } from '@/types'

const props = defineProps<{
  holdings: HoldingRow[]
  loading: boolean
  selected: Record<string, boolean>
  quantities: Record<string, MoveQuantity>
}>()

const moveAll = defineModel<boolean>('moveAll', { required: true })

const emit = defineEmits<{
  select: [holdingId: string, checked: boolean]
  'update-quantity': [holdingId: string, quantity: MoveQuantity]
}>()

function amountLine(holding: HoldingRow): string {
  return holding.quantity != null
    ? `Disponível: ${fmt.quantity(holding.quantity)}`
    : fmt.money(holding.costBasis, holding.walletCurrency)
}

function secondLine(holding: HoldingRow): string {
  return [maturityDateText(holding), amountLine(holding)].filter(Boolean).join(' · ')
}

const checked = computed(() =>
  moveAll.value
    ? Object.fromEntries(props.holdings.map((holding) => [holding.id, true]))
    : props.selected,
)
</script>

<template>
  <SelectableHoldingList
    v-model:move-all="moveAll"
    :holdings="holdings"
    :loading="loading"
    :selected="selected"
    :checked="checked"
    :second-line="secondLine"
    empty-text="Nenhum investimento ativo nesta carteira."
    item-test-id="move-item"
    @select="(holdingId, value) => emit('select', holdingId, value)"
  >
    <template #extra="{ holding, displayName }">
      <b-field
        v-if="takesQuantity(holding) && selected[holding.id] && !moveAll"
        class="move-item-quantity mb-0"
        :type="exceedsRemaining(holding, quantities[holding.id]) ? 'is-danger' : ''"
        :message="exceedsRemaining(holding, quantities[holding.id]) ? 'Maior que o disponível' : ''"
      >
        <NumberInput
          :model-value="quantities[holding.id] ?? ''"
          mode="decimal"
          :placeholder="`Tudo (${fmt.quantity(holding.quantity ?? 0)})`"
          size="is-small"
          :aria-label="`Quantidade de ${displayName}`"
          data-testid="move-quantity"
          @update:model-value="
            (quantity: MoveQuantity) => emit('update-quantity', holding.id, quantity)
          "
        />
      </b-field>
    </template>
  </SelectableHoldingList>
</template>

<style scoped>
.move-item-quantity {
  width: 150px;
}
</style>
