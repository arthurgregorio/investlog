<script setup lang="ts">
import { fmt } from '@/composables/useFormat'
import { useIsPhone } from '@/composables/useIsPhone'
import type { ReinvestmentRow, ReinvestmentSide } from '@/types'

defineProps<{ rows: ReinvestmentRow[] }>()

const isPhone = useIsPhone()

function sideLabel(side: ReinvestmentSide): string {
  return side.ticker ?? side.name
}

function walletsLabel({ source, destination }: ReinvestmentRow): string {
  if (source.walletName === destination.walletName) return source.walletName
  return `${source.walletName} → ${destination.walletName}`
}
</script>

<template>
  <div class="table-scroll">
    <table data-testid="data-table" class="inv-table" :class="{ 'phone-table': isPhone }">
      <thead v-if="!isPhone">
        <tr>
          <th>Data</th>
          <th>Origem</th>
          <th>Destino</th>
          <th class="c-num has-text-right">Reinvestido</th>
          <th class="c-num has-text-right">Resultado</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="reinvestment in rows" :key="reinvestment.id" data-testid="reinvestment-row">
          <template v-if="isPhone">
            <td>
              <div class="has-text-weight-bold">
                {{ sideLabel(reinvestment.source) }}
                <b-icon icon="arrow-right" size="is-small" aria-hidden="true" />
                <span class="is-sr-only">para</span>
                {{ sideLabel(reinvestment.destination) }}
              </div>
              <div class="is-size-7 has-text-muted">{{ walletsLabel(reinvestment) }}</div>
              <div class="t-name c-num">{{ fmt.date(reinvestment.reinvestmentDate) }}</div>
            </td>
            <td class="c-num has-text-right phone-figures">
              <div class="has-text-weight-bold">
                {{ fmt.money(reinvestment.amount, reinvestment.currency) }}
              </div>
              <div
                data-testid="reinvestment-result"
                :class="reinvestment.profit >= 0 ? 'gl-up' : 'gl-down'"
              >
                {{ fmt.moneySigned(reinvestment.profit, reinvestment.currency) }}
              </div>
            </td>
          </template>
          <template v-else>
            <td>{{ fmt.date(reinvestment.reinvestmentDate) }}</td>
            <td>
              <div class="has-text-weight-bold">{{ sideLabel(reinvestment.source) }}</div>
              <div class="is-size-7 has-text-muted">{{ reinvestment.source.walletName }}</div>
            </td>
            <td>
              <div class="has-text-weight-bold">{{ sideLabel(reinvestment.destination) }}</div>
              <div class="is-size-7 has-text-muted">{{ reinvestment.destination.walletName }}</div>
            </td>
            <td class="c-num has-text-right">
              {{ fmt.money(reinvestment.amount, reinvestment.currency) }}
            </td>
            <td
              class="c-num has-text-right"
              :class="reinvestment.profit >= 0 ? 'gl-up' : 'gl-down'"
            >
              {{ fmt.moneySigned(reinvestment.profit, reinvestment.currency) }}
            </td>
          </template>
        </tr>
      </tbody>
    </table>
  </div>
</template>
