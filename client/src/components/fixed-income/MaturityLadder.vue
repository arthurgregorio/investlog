<script setup lang="ts">
import { computed } from 'vue'
import Card from '@/components/ui/Card.vue'
import { fmt } from '@/composables/useFormat'
import { countText, maturityCellText, maturityGroups, maturityYears } from '@/utils/fixedIncome'
import { maturityToneClass } from '@/utils/maturity'
import type { FixedIncomeFund, FixedIncomeSummary } from '@/types'

const props = defineProps<{ summary: FixedIncomeSummary }>()

const years = computed(() => maturityYears(props.summary.funds))
const groups = computed(() => maturityGroups(props.summary.funds, props.summary.currency))

function money(amount: number): string {
  return fmt.money(amount, props.summary.currency)
}

function toneClass(fund: FixedIncomeFund): string {
  return (fund.daysToMaturity ?? 0) < 0 ? '' : maturityToneClass(fund)
}
</script>

<template>
  <div class="card table-card mb-0" data-testid="maturity-ladder">
    <div class="px-5 pt-4 pb-3">
      <h2 class="chart-title">Escada de vencimentos</h2>
      <p class="is-size-7 has-text-muted mt-1">
        Quanto volta em cada ano, pelo valor atual informado, sem projeção de rendimento
      </p>
      <div v-if="years.length" class="fixed-grid has-4-cols has-2-cols-mobile mt-3 mb-0">
        <div class="grid is-gap-2">
          <div v-for="year in years" :key="year.year" class="cell">
            <Card class="p-3" data-testid="maturity-year">
              <p class="is-size-7 has-text-muted">{{ year.year }}</p>
              <p class="has-text-weight-bold c-num">{{ money(year.amount) }}</p>
              <p class="is-size-7 has-text-muted">
                {{ countText(year.fundCount, 'fundo', 'fundos') }}
              </p>
            </Card>
          </div>
        </div>
      </div>
    </div>
    <div class="table-wrap">
      <div class="table-scroll">
        <table data-testid="data-table" class="inv-table">
          <thead>
            <tr>
              <th class="is-hidden-mobile">Vencimento</th>
              <th>Investimento</th>
              <th class="is-hidden-mobile">Emissor</th>
              <th class="c-num has-text-right">Valor atual</th>
            </tr>
          </thead>
          <tbody>
            <template v-for="group in groups" :key="group.key">
              <tr>
                <td
                  colspan="4"
                  class="has-text-weight-bold"
                  :class="{ 'has-text-danger-on-scheme': group.overdue }"
                  data-testid="maturity-group"
                >
                  {{ group.title }}
                </td>
              </tr>
              <tr v-for="fund in group.funds" :key="fund.holdingId" data-testid="maturity-row">
                <td class="c-num is-hidden-mobile" :class="toneClass(fund)">
                  {{ maturityCellText(fund) }}
                </td>
                <td>
                  <div class="has-text-weight-semibold">{{ fund.name }}</div>
                  <div class="is-size-7 is-hidden-tablet" :class="toneClass(fund)">
                    {{ maturityCellText(fund) }}
                  </div>
                </td>
                <td class="is-hidden-mobile">
                  <span v-if="!fund.issuer" class="gl-empty">—</span>
                  <template v-else>{{ fund.issuer }}</template>
                </td>
                <td class="c-num has-text-right has-text-weight-bold">
                  {{ money(fund.currentValue) }}
                </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>
