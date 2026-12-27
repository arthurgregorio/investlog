<script setup lang="ts">
import { ref, watch } from 'vue'
import GainChip from '@/components/ui/GainChip.vue'
import { fmt } from '@/composables/useFormat'
import { useIsPhone } from '@/composables/useIsPhone'
import type { ResultRow } from '@/types'

const props = defineProps<{ rows: ResultRow[] }>()

const isPhone = useIsPhone()
const openId = ref<string | null>(null)

watch(
  () => props.rows,
  () => {
    openId.value = null
  },
)

function toggle(withdrawal: ResultRow) {
  openId.value = openId.value === withdrawal.id ? null : withdrawal.id
}

function toggleOnPhone(withdrawal: ResultRow) {
  if (isPhone.value) toggle(withdrawal)
}

function assetLabel(withdrawal: ResultRow): string {
  return withdrawal.ticker ?? withdrawal.holdingName
}

function assetDetail(withdrawal: ResultRow): string {
  if (withdrawal.ticker == null || withdrawal.holdingName === withdrawal.ticker) {
    return withdrawal.walletName
  }
  return `${withdrawal.holdingName} · ${withdrawal.walletName}`
}

function profitPercentage(withdrawal: ResultRow): number | null {
  return withdrawal.costBasis ? (withdrawal.profit / withdrawal.costBasis) * 100 : null
}

function details(withdrawal: ResultRow) {
  const { quantity, grossAmount, fees, taxes, costBasis, walletCurrency } = withdrawal
  const money = (amount: number) => fmt.money(amount, walletCurrency)
  return [
    {
      testId: 'withdrawal-quantity',
      label: 'Quantidade',
      value: quantity == null ? '—' : fmt.quantity(quantity),
    },
    {
      testId: 'withdrawal-unit-price',
      label: 'Preço na venda',
      value: quantity == null ? '—' : money(grossAmount / quantity),
    },
    { testId: 'withdrawal-gross', label: 'Valor bruto', value: money(grossAmount) },
    { testId: 'withdrawal-costs', label: 'Taxas e impostos', value: money(fees + taxes) },
    { testId: 'withdrawal-cost-basis', label: 'Custo da posição', value: money(costBasis) },
  ]
}
</script>

<template>
  <div class="table-scroll">
    <table
      data-testid="data-table"
      class="inv-table withdrawals-table"
      :class="{ 'phone-table': isPhone }"
    >
      <thead v-if="!isPhone">
        <tr>
          <th>Data</th>
          <th>Ativo</th>
          <th class="c-num has-text-right">Quantidade</th>
          <th class="c-num has-text-right">Preço na venda</th>
          <th class="c-num has-text-right">Valor bruto</th>
          <th class="c-num has-text-right">Taxas e impostos</th>
          <th class="c-num has-text-right">Valor líquido</th>
          <th class="c-num has-text-right">Custo da posição</th>
          <th class="c-num has-text-right">Resultado</th>
        </tr>
      </thead>
      <tbody>
        <template v-for="withdrawal in rows" :key="withdrawal.id">
          <tr
            data-testid="withdrawal-row"
            :class="{ 'phone-open': isPhone && openId === withdrawal.id }"
            @click="toggleOnPhone(withdrawal)"
          >
            <template v-if="isPhone">
              <td>
                <div data-testid="withdrawal-asset" class="has-text-weight-bold">
                  {{ assetLabel(withdrawal) }}
                </div>
                <div class="is-size-7 has-text-muted">{{ assetDetail(withdrawal) }}</div>
                <div class="t-name c-num">{{ fmt.date(withdrawal.resultDate) }}</div>
              </td>
              <td class="c-num has-text-right phone-figures">
                <div class="has-text-weight-bold" data-testid="withdrawal-net">
                  {{ fmt.money(withdrawal.netAmount, withdrawal.walletCurrency) }}
                </div>
                <div data-testid="withdrawal-result">
                  <GainChip
                    :value="withdrawal.profit"
                    :percentage="profitPercentage(withdrawal)"
                    :currency="withdrawal.walletCurrency"
                    stacked
                  />
                </div>
              </td>
              <td class="phone-action">
                <b-button
                  type="is-ghost"
                  class="touch-target"
                  :icon-left="openId === withdrawal.id ? 'chevron-up' : 'chevron-down'"
                  aria-label="Detalhes do resgate"
                  :aria-expanded="openId === withdrawal.id"
                  data-testid="withdrawal-toggle"
                  @click.stop="toggle(withdrawal)"
                />
              </td>
            </template>
            <template v-else>
              <td>{{ fmt.date(withdrawal.resultDate) }}</td>
              <td>
                <div data-testid="withdrawal-asset" class="has-text-weight-bold">
                  {{ assetLabel(withdrawal) }}
                </div>
                <div class="is-size-7 has-text-muted">{{ assetDetail(withdrawal) }}</div>
              </td>
              <td class="c-num has-text-right" data-testid="withdrawal-quantity">
                <span v-if="withdrawal.quantity == null" class="gl-empty">—</span>
                <template v-else>{{ fmt.quantity(withdrawal.quantity) }}</template>
              </td>
              <td class="c-num has-text-right" data-testid="withdrawal-unit-price">
                <span v-if="withdrawal.quantity == null" class="gl-empty">—</span>
                <template v-else>
                  {{
                    fmt.money(
                      withdrawal.grossAmount / withdrawal.quantity,
                      withdrawal.walletCurrency,
                    )
                  }}
                </template>
              </td>
              <td class="c-num has-text-right" data-testid="withdrawal-gross">
                {{ fmt.money(withdrawal.grossAmount, withdrawal.walletCurrency) }}
              </td>
              <td class="c-num has-text-right" data-testid="withdrawal-costs">
                {{ fmt.money(withdrawal.fees + withdrawal.taxes, withdrawal.walletCurrency) }}
              </td>
              <td class="c-num has-text-right has-text-weight-bold" data-testid="withdrawal-net">
                {{ fmt.money(withdrawal.netAmount, withdrawal.walletCurrency) }}
              </td>
              <td class="c-num has-text-right" data-testid="withdrawal-cost-basis">
                {{ fmt.money(withdrawal.costBasis, withdrawal.walletCurrency) }}
              </td>
              <td class="c-num has-text-right" data-testid="withdrawal-result">
                <GainChip
                  :value="withdrawal.profit"
                  :percentage="profitPercentage(withdrawal)"
                  :currency="withdrawal.walletCurrency"
                  stacked
                />
              </td>
            </template>
          </tr>
          <tr v-if="isPhone && openId === withdrawal.id" class="phone-detail">
            <td colspan="3">
              <dl class="drawer-stats" data-testid="withdrawal-details">
                <div v-for="detail in details(withdrawal)" :key="detail.label" class="drawer-stat">
                  <dt class="drawer-label">{{ detail.label }}</dt>
                  <dd class="has-text-weight-bold c-num" :data-testid="detail.testId">
                    {{ detail.value }}
                  </dd>
                </div>
              </dl>
            </td>
          </tr>
        </template>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
.inv-table.phone-table > tbody > tr.phone-open > td {
  border-bottom: none;
}

.inv-table.phone-table > tbody > tr.phone-detail > td {
  padding-top: 0;
}

.phone-detail .drawer-stat:last-child:nth-child(odd) {
  grid-column: 1 / -1;
}
</style>
