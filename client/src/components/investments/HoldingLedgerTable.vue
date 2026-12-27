<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, useTemplateRef, watch } from 'vue'
import GainChip from '@/components/ui/GainChip.vue'
import { fmt } from '@/composables/useFormat'
import { useDisplayMoney } from '@/composables/useDisplayMoney'
import { INCOME_TYPE_LABELS } from '@/utils/incomeLabels'
import { LEDGER_PAGE_SIZE, type LedgerRow } from '@/utils/holdingLedger'
import type { HoldingRow, LedgerEntryType } from '@/types'

const props = defineProps<{
  entries: LedgerRow[]
  count: number
  hasMore: boolean
  loadingPage: boolean
  pageFailed: boolean
  isFund: boolean
  isAdmin: boolean
  row: HoldingRow
}>()

const emit = defineEmits<{
  'delete-purchase': [entryId: string]
  'delete-withdrawal': [resultId: string]
  'edit-purchase': [entry: LedgerRow]
  'edit-income': [entry: LedgerRow]
  'delete-income': [entryId: string]
  'load-more': []
}>()

const { formatConverted, toDisplayCurrency } = useDisplayMoney()

function money(amount: number): string {
  return formatConverted(amount, props.row.walletCurrency)
}

function displayAmount(amount: number) {
  return toDisplayCurrency(amount, props.row.walletCurrency)
}

function movementLabel(type: LedgerEntryType): string {
  if (type === 'INCOME') return 'Provento'
  if (type === 'REINVESTMENT') return 'Reinvestimento'
  if (type === 'WITHDRAWAL') return props.isFund ? 'Resgate' : 'Venda'
  return props.isFund ? 'Aporte' : 'Compra'
}

const TAG_CLASSES: Record<LedgerEntryType, string> = {
  PURCHASE: 'lt-purchase',
  WITHDRAWAL: 'lt-withdrawal',
  REINVESTMENT: 'lt-reinvestment',
  INCOME: 'lt-income',
}

const AMOUNT_ONLY_LABELS: Record<LedgerEntryType, string> = {
  PURCHASE: 'Valor aportado',
  WITHDRAWAL: 'Valor resgatado',
  REINVESTMENT: 'Valor reinvestido',
  INCOME: 'Valor recebido',
}

function movementDetail(entry: LedgerRow): string {
  if (entry.incomeType) return INCOME_TYPE_LABELS[entry.incomeType]
  if (entry.quantity == null) return AMOUNT_ONLY_LABELS[entry.type]
  const signedQuantity = (entry.quantity >= 0 ? '+' : '−') + fmt.quantity(Math.abs(entry.quantity))
  return entry.unitPrice == null ? signedQuantity : `${signedQuantity} × ${money(entry.unitPrice)}`
}

function isEditable(entry: LedgerRow): boolean {
  return entry.type === 'PURCHASE' || entry.type === 'INCOME'
}

function isRemovable(entry: LedgerRow): boolean {
  if (entry.type === 'INCOME') return true
  return props.isAdmin && entry.type !== 'REINVESTMENT'
}

function editEntry(entry: LedgerRow) {
  if (entry.type === 'INCOME') emit('edit-income', entry)
  else emit('edit-purchase', entry)
}

function deleteEntry(entry: LedgerRow) {
  if (entry.type === 'INCOME') emit('delete-income', entry.id)
  else if (entry.type === 'PURCHASE') emit('delete-purchase', entry.id)
  else emit('delete-withdrawal', entry.id)
}

const line = useTemplateRef<HTMLElement>('line')

const pageState = computed(() => {
  if (props.pageFailed) return 'failed'
  if (props.loadingPage) return 'loading'
  if (props.hasMore) return 'more'
  return props.count > LEDGER_PAGE_SIZE ? 'end' : null
})

let observer: IntersectionObserver | undefined

watch(
  [line, pageState, () => props.entries],
  ([element, state]) => {
    observer?.disconnect()
    if (!element || state !== 'more') return
    observer = new IntersectionObserver(
      (records) => {
        if (records.some((record) => record.isIntersecting)) emit('load-more')
      },
      { root: element.closest('.sidebar-content') },
    )
    observer.observe(element)
  },
  { flush: 'post' },
)

watch(pageState, async () => {
  if (!line.value?.contains(document.activeElement)) return
  await nextTick()
  const target = line.value?.querySelector('button') ?? line.value
  target?.focus({ preventScroll: true })
})

onBeforeUnmount(() => observer?.disconnect())
</script>

<template>
  <div class="is-flex is-align-items-center is-gap-1 mb-1">
    <h3 data-testid="ledger-title" class="ledger-title">Movimentações</h3>
    <span data-testid="ledger-count" class="ledger-count">{{ count }}</span>
  </div>

  <ul data-testid="ledger-list" class="ledger-list">
    <li
      v-for="entry in entries"
      :key="entry.id"
      data-testid="ledger-item"
      class="ledger-item c-num"
    >
      <div class="ledger-when">
        <span data-testid="ledger-tag" class="ledger-tag" :class="TAG_CLASSES[entry.type]">
          {{ movementLabel(entry.type) }}
        </span>
        <span class="has-text-muted" data-testid="ledger-date">{{ fmt.date(entry.date) }}</span>
      </div>
      <div class="ledger-detail is-flex is-flex-direction-column is-gap-0.5">
        <span data-testid="ledger-detail">{{ movementDetail(entry) }}</span>
        <span v-if="entry.costs != null" class="ledger-note" data-testid="ledger-costs">
          taxas + impostos {{ money(entry.costs) }}
        </span>
        <span v-if="entry.tax" class="ledger-note" data-testid="ledger-tax">
          imposto {{ money(entry.tax) }}
        </span>
      </div>
      <div
        class="ledger-figures is-flex is-flex-direction-column is-align-items-flex-end is-gap-0.5"
      >
        <span class="has-text-weight-bold" data-testid="ledger-amount">{{
          money(entry.amount)
        }}</span>
        <GainChip
          v-if="entry.profit != null"
          :value="displayAmount(entry.profit).amount"
          :currency="displayAmount(entry.profit).currency"
          data-testid="ledger-result"
        />
      </div>
      <div class="ledger-actions is-flex is-justify-content-flex-end is-gap-0.5">
        <b-button
          v-if="isEditable(entry)"
          type="is-ghost"
          size="is-small"
          icon-left="pencil"
          class="touch-target"
          :aria-label="`Editar ${movementLabel(entry.type).toLowerCase()} de ${fmt.date(entry.date)}`"
          data-testid="ledger-edit"
          @click="editEntry(entry)"
        />
        <b-button
          v-if="isRemovable(entry)"
          outlined
          type="is-danger"
          size="is-small"
          icon-left="delete"
          class="touch-target"
          :aria-label="`Remover ${movementLabel(entry.type).toLowerCase()} de ${fmt.date(entry.date)}`"
          data-testid="ledger-delete"
          @click="deleteEntry(entry)"
        />
      </div>
    </li>
  </ul>

  <div
    v-if="pageState"
    ref="line"
    class="ledger-more is-flex is-align-items-center is-justify-content-center is-gap-1 is-size-7"
    tabindex="-1"
    aria-live="polite"
    data-testid="ledger-more"
  >
    <b-button
      v-if="pageState === 'more'"
      type="is-ghost"
      size="is-small"
      icon-left="chevron-down"
      @click="emit('load-more')"
    >
      Carregar mais
    </b-button>
    <template v-else-if="pageState === 'loading'">
      <b-icon icon="loading" size="is-small" custom-class="mdi-spin" />
      Carregando mais movimentações…
    </template>
    <b-message
      v-else-if="pageState === 'failed'"
      type="is-danger"
      size="is-small"
      class="is-flex-grow-1 mb-0"
    >
      <div class="is-flex is-align-items-center is-justify-content-space-between is-gap-2">
        <span>Não foi possível carregar mais movimentações.</span>
        <b-button
          type="is-danger"
          outlined
          size="is-small"
          icon-left="refresh"
          @click="emit('load-more')"
        >
          Tentar de novo
        </b-button>
      </div>
    </b-message>
    <template v-else>Todas as movimentações foram carregadas</template>
  </div>
</template>

<style scoped>
.ledger-title {
  font-size: 14px;
  font-weight: 700;
}

.ledger-count {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 9px;
  background: var(--tag-bg);
  color: var(--text-2);
  font-size: 11px;
  font-weight: 700;
}

.ledger-list {
  display: grid;
  grid-template-columns: minmax(84px, 1fr) minmax(0, 1.3fr) auto auto;
  column-gap: 12px;
  margin: 0;
  padding: 0;
  list-style: none;
}

.ledger-item {
  display: grid;
  grid-column: 1 / -1;
  grid-template-columns: subgrid;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid var(--border-2);
  font-size: 13px;
}

.ledger-item:last-child {
  border-bottom: none;
}

.ledger-when {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 0.25rem;
}

.ledger-tag {
  display: inline-flex;
  font-size: 9.5px;
  font-weight: 700;
  letter-spacing: 0.03em;
  text-transform: uppercase;
  padding: 2px 6px;
  border-radius: 5px;
}

.lt-purchase {
  background: var(--up-soft);
  color: var(--up);
}

.lt-withdrawal {
  background: var(--withdrawal-soft);
  color: var(--withdrawal-text);
}

.lt-reinvestment {
  background: var(--primary-soft);
  color: var(--primary-text);
}

.lt-income {
  background: var(--income-soft);
  color: var(--income-text);
}

.ledger-note {
  font-size: 11px;
  color: var(--text-muted);
}

.ledger-more {
  min-height: 44px;
  padding-top: 10px;
  border-top: 1px solid var(--border-2);
  color: var(--text-muted);
}

@media (width <= 768px) {
  .ledger-list {
    grid-template-columns: minmax(0, 1fr) auto;
  }

  .ledger-item {
    grid-template-areas:
      'when figures'
      'detail actions';
    row-gap: 6px;
  }

  .ledger-when {
    grid-area: when;
    flex-direction: row;
    align-items: center;
    gap: 0.5rem;
  }

  .ledger-figures {
    grid-area: figures;
  }

  .ledger-detail {
    grid-area: detail;
  }

  .ledger-actions {
    grid-area: actions;
  }
}
</style>
