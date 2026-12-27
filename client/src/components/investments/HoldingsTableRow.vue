<script setup lang="ts">
import { computed } from 'vue'
import FrozenBadge from '@/components/ui/FrozenBadge.vue'
import GainChip from '@/components/ui/GainChip.vue'
import RowValueDate from '@/components/investments/RowValueDate.vue'
import HoldingSubtitle from '@/components/ui/HoldingSubtitle.vue'
import TickerBadge from '@/components/ui/TickerBadge.vue'
import WalletKindMeta from '@/components/ui/WalletKindMeta.vue'
import { useDisplayMoney } from '@/composables/useDisplayMoney'
import { fmt } from '@/composables/useFormat'
import { holdingTypeLabel } from '@/utils/holdingLabels'
import { badgeColor } from '@/utils/walletTypes'
import { valueDateNote } from '@/utils/valueDate'
import type { HoldingRow } from '@/types'

const props = defineProps<{
  row: HoldingRow
  current: boolean
  showWalletColumn: boolean
  convertToDisplayCurrency: boolean
  phone?: boolean
  spanActions?: boolean
}>()
const emit = defineEmits<{ open: []; 'add-position': []; 'update-price': [] }>()

const { displayAmount, formatDisplayAmount } = useDisplayMoney()

const isFund = computed(() => props.row.kind === 'FUNDS')
const displayName = computed(() => props.row.ticker ?? props.row.name)

const averagePrice = computed(() =>
  !isFund.value && props.row.quantity ? props.row.costBasis / props.row.quantity : null,
)

const valueNote = computed(() => valueDateNote(props.row))
const quantityAtPrice = computed(() =>
  isFund.value || props.row.quantity == null || props.row.currentPrice == null
    ? null
    : `${fmt.quantity(props.row.quantity)} × ${money(props.row.currentPrice)}`,
)

const walletName = computed(() => (props.showWalletColumn ? props.row.walletName : undefined))

const gain = computed(() =>
  props.row.gain == null
    ? null
    : displayAmount(props.row.gain, props.row.walletCurrency, props.convertToDisplayCurrency),
)

const addLabel = computed(() => (isFund.value ? 'Registrar novo aporte' : 'Registrar nova compra'))
const updateLabel = computed(() => (isFund.value ? 'Atualizar valor atual' : 'Atualizar preço'))

function money(amount: number): string {
  return formatDisplayAmount(amount, props.row.walletCurrency, props.convertToDisplayCurrency)
}
</script>

<template>
  <tr
    data-testid="holding-row"
    class="inv-row"
    :class="{ 'is-current': current, 'is-frozen': row.frozen }"
    @click="emit('open')"
  >
    <td>
      <div class="is-flex is-align-items-center is-gap-1.5">
        <FrozenBadge v-if="row.frozen" />
        <TickerBadge v-else :ticker="displayName" :color="badgeColor(row.ticker, row.kind)" />
        <div class="name-meta">
          <button
            data-testid="open-holding"
            type="button"
            class="t-ticker open-holding"
            aria-haspopup="dialog"
            :data-open-holding="row.id"
            @click.stop="emit('open')"
          >
            {{ displayName }}
          </button>
          <HoldingSubtitle :holding="row" />
          <template v-if="phone">
            <div
              v-if="quantityAtPrice"
              data-testid="phone-quantity"
              class="t-name c-num phone-wrap"
            >
              {{ quantityAtPrice }}
            </div>
            <WalletKindMeta
              data-testid="phone-kind"
              class="phone-kind"
              :kind="row.kind"
              :wallet-name="walletName"
              :tag-label="holdingTypeLabel(row)"
            />
          </template>
        </div>
      </div>
    </td>
    <td
      v-if="phone"
      data-testid="phone-figures"
      class="c-num has-text-right phone-figures"
      :colspan="spanActions ? 2 : undefined"
    >
      <div class="has-text-weight-bold">
        <span v-if="row.currentValue == null" class="gl-empty">—</span>
        <template v-else>{{ money(row.currentValue) }}</template>
      </div>
      <RowValueDate v-if="valueNote" :note="valueNote" />
      <GainChip
        :value="gain?.amount ?? null"
        :percentage="row.gainPct"
        :currency="gain?.currency"
        stacked
      />
    </td>
    <template v-else>
      <td>
        <WalletKindMeta
          class="kind-meta"
          :kind="row.kind"
          :wallet-name="walletName"
          :tag-label="holdingTypeLabel(row)"
        />
      </td>
      <td data-testid="row-cell-quantity" class="c-num has-text-right">
        {{ isFund || row.quantity == null ? '—' : fmt.quantity(row.quantity) }}
      </td>
      <td
        data-testid="row-cell-average-price"
        class="c-num has-text-right has-text-weight-semibold"
      >
        <span v-if="averagePrice == null" class="gl-empty">—</span>
        <template v-else>{{ money(averagePrice) }}</template>
      </td>
      <td data-testid="row-cell-current-price" class="c-num has-text-right">
        <span v-if="isFund || row.currentPrice == null" class="gl-empty">—</span>
        <template v-else>{{ money(row.currentPrice) }}</template>
      </td>
      <td data-testid="row-cell-value" class="c-num has-text-right has-text-weight-bold">
        <span v-if="row.currentValue == null" class="gl-empty">—</span>
        <template v-else>{{ money(row.currentValue) }}</template>
        <RowValueDate v-if="valueNote" :note="valueNote" />
      </td>
      <td data-testid="row-cell-gain" class="c-num has-text-right">
        <GainChip
          :value="gain?.amount ?? null"
          :percentage="row.gainPct"
          :currency="gain?.currency"
          stacked
        />
      </td>
      <td class="c-act is-wide">
        <div class="is-flex is-justify-content-flex-end">
          <b-tooltip :label="addLabel" position="is-left">
            <b-button
              type="is-ghost"
              icon-left="plus"
              :aria-label="`${addLabel} — ${displayName}`"
              :disabled="row.frozen"
              data-testid="row-add-position"
              @click.stop="emit('add-position')"
            />
          </b-tooltip>
          <b-tooltip :label="updateLabel" position="is-left">
            <b-button
              type="is-ghost"
              icon-left="currency-usd"
              :aria-label="`${updateLabel} — ${displayName}`"
              data-testid="row-update-price"
              @click.stop="emit('update-price')"
            />
          </b-tooltip>
        </div>
      </td>
    </template>
  </tr>
</template>

<style scoped>
.inv-row {
  cursor: pointer;
}
</style>
