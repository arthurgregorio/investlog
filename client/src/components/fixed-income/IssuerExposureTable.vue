<script setup lang="ts">
import { computed } from 'vue'
import FieldLabel from '@/components/ui/FieldLabel.vue'
import { fmt } from '@/composables/useFormat'
import { countText, limitText, shareText } from '@/utils/fixedIncome'
import type { FixedIncomeSummary, IssuerExposure } from '@/types'

const props = defineProps<{ summary: FixedIncomeSummary }>()

function money(amount: number): string {
  return fmt.money(amount, props.summary.currency)
}

const concentrationText = computed(() => {
  const { enabled, limitPercentage } = props.summary.concentration
  return enabled
    ? `aviso acima de ${limitText(limitPercentage)} sem cobertura`
    : 'aviso de concentração desligado'
})

const withoutIssuerShare = computed(() => {
  const { netWorth, withoutIssuer } = props.summary
  return netWorth > 0 ? (withoutIssuer.amount / netWorth) * 100 : null
})

function limitUsage(issuer: IssuerExposure): number {
  return Math.min(100, (issuer.coveredAmount / props.summary.fgcLimit) * 100)
}
</script>

<template>
  <div class="card table-card mb-0" data-testid="issuer-exposure">
    <div class="px-5 pt-4 pb-2">
      <h2 class="chart-title">Exposição por emissor</h2>
      <p class="is-size-7 has-text-muted mt-1">
        Valor atual somado em todas as carteiras · {{ concentrationText }} ·
        <router-link :to="{ name: 'notifications', hash: '#concentration' }">Alterar</router-link>
      </p>
    </div>
    <div class="table-wrap">
      <div class="table-scroll">
        <table data-testid="data-table" class="inv-table">
          <thead>
            <tr>
              <th>Emissor</th>
              <th class="c-num has-text-right is-hidden-mobile">Coberto pelo FGC</th>
              <th class="c-num has-text-right is-hidden-mobile">Sem cobertura</th>
              <th class="c-num has-text-right">Total</th>
              <th>
                <FieldLabel
                  text="Limite do FGC"
                  tip="R$ 250 mil por CPF em cada conglomerado, até R$ 1 milhão a cada 4 anos."
                />
              </th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="issuer in summary.issuers" :key="issuer.issuer" data-testid="issuer-row">
              <td>
                <div class="has-text-weight-bold">{{ issuer.issuer }}</div>
                <div class="is-size-7 has-text-muted">
                  {{ countText(issuer.fundCount, 'fundo', 'fundos') }}
                </div>
              </td>
              <td class="c-num has-text-right is-hidden-mobile">
                <span v-if="issuer.coveredAmount === 0" class="gl-empty">—</span>
                <template v-else>{{ money(issuer.coveredAmount) }}</template>
              </td>
              <td
                class="c-num has-text-right is-hidden-mobile"
                :class="{
                  'has-text-warning-on-scheme has-text-weight-semibold': issuer.overConcentration,
                }"
              >
                <span v-if="issuer.notCoveredAmount === 0" class="gl-empty">—</span>
                <template v-else>{{ money(issuer.notCoveredAmount) }}</template>
              </td>
              <td class="c-num has-text-right has-text-weight-bold">
                {{ money(issuer.totalAmount) }}
                <div
                  v-if="issuer.netWorthPercentage != null"
                  class="is-size-7 has-text-muted has-text-weight-normal"
                >
                  {{ shareText(issuer.netWorthPercentage) }}
                </div>
              </td>
              <td data-testid="fgc-limit">
                <template v-if="issuer.coveredAmount > 0">
                  <progress
                    class="progress is-small mb-1"
                    :class="issuer.fgcExcessAmount > 0 ? 'is-danger' : 'is-success'"
                    max="100"
                    :value="limitUsage(issuer)"
                    :aria-label="`Uso do limite do FGC em ${issuer.issuer}`"
                  />
                  <div class="is-size-7">
                    <span
                      v-if="issuer.fgcExcessAmount > 0"
                      class="has-text-danger-on-scheme has-text-weight-semibold"
                    >
                      {{ money(issuer.fgcExcessAmount) }} acima
                    </span>
                    <span v-else class="has-text-muted">
                      {{ money(issuer.fgcRemainingAmount ?? 0) }} livres
                    </span>
                  </div>
                </template>
                <span v-else-if="issuer.treasury" class="is-size-7 has-text-muted">
                  Garantia do Tesouro
                </span>
                <span v-else class="gl-empty">—</span>
              </td>
            </tr>
            <tr v-if="summary.withoutIssuer.fundCount > 0" data-testid="without-issuer-row">
              <td>
                <div class="has-text-muted">Sem emissor informado</div>
                <div class="is-size-7 has-text-muted">
                  {{ countText(summary.withoutIssuer.fundCount, 'fundo', 'fundos') }}
                </div>
              </td>
              <td class="c-num has-text-right is-hidden-mobile"><span class="gl-empty">—</span></td>
              <td class="c-num has-text-right is-hidden-mobile"><span class="gl-empty">—</span></td>
              <td class="c-num has-text-right has-text-weight-bold">
                {{ money(summary.withoutIssuer.amount) }}
                <div
                  v-if="withoutIssuerShare != null"
                  class="is-size-7 has-text-muted has-text-weight-normal"
                >
                  {{ shareText(withoutIssuerShare) }}
                </div>
              </td>
              <td><span class="gl-empty">—</span></td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>
