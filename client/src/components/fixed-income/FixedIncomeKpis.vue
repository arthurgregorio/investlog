<script setup lang="ts">
import { computed } from 'vue'
import KpiCard from '@/components/ui/KpiCard.vue'
import { fmt } from '@/composables/useFormat'
import { countText } from '@/utils/fixedIncome'
import type { FixedIncomeSummary } from '@/types'

const props = defineProps<{ summary: FixedIncomeSummary }>()

function compact(amount: number): string {
  return fmt.money(amount, props.summary.currency, { compact: true })
}

const kpis = computed(() => {
  const { withIssuer, covered, maturingIn12Months, withoutIssuer } = props.summary
  const maturing = countText(maturingIn12Months.fundCount, 'fundo', 'fundos')
  return [
    {
      key: 'with-issuer',
      label: 'Com emissor informado',
      amount: withIssuer.amount,
      foot: `${countText(withIssuer.issuerCount, 'emissor', 'emissores')} · ${countText(withIssuer.fundCount, 'fundo', 'fundos')}`,
    },
    {
      key: 'covered',
      label: 'Coberto pelo FGC',
      amount: covered.guaranteedAmount,
      foot:
        covered.excessAmount > 0
          ? `${compact(covered.excessAmount)} acima do limite por emissor`
          : '',
    },
    {
      key: 'maturing',
      label: 'Vence em 12 meses',
      amount: maturingIn12Months.amount,
      foot: maturingIn12Months.nextMaturityDate
        ? `${maturing} · próximo em ${fmt.date(maturingIn12Months.nextMaturityDate)}`
        : maturing,
    },
    {
      key: 'without-issuer',
      label: 'Sem emissor',
      amount: withoutIssuer.amount,
      foot: countText(
        withoutIssuer.fundCount,
        'fundo não entra na análise',
        'fundos não entram na análise',
      ),
    },
  ]
})
</script>

<template>
  <div class="fixed-grid has-4-cols has-1-cols-mobile">
    <div class="grid">
      <div v-for="kpi in kpis" :key="kpi.key" class="cell">
        <KpiCard :label="kpi.label" :value="compact(kpi.amount)" :value-test-id="`kpi-${kpi.key}`">
          <template #foot>
            <span class="kpi-sub">{{ kpi.foot }}</span>
          </template>
        </KpiCard>
      </div>
    </div>
  </div>
</template>
