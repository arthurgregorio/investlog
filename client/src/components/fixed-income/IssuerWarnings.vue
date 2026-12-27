<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { fmt } from '@/composables/useFormat'
import { limitText, shareText } from '@/utils/fixedIncome'
import type { FixedIncomeSummary } from '@/types'

const props = defineProps<{ summary: FixedIncomeSummary }>()

const router = useRouter()

function money(amount: number): string {
  return fmt.money(amount, props.summary.currency)
}

const overFgcLimit = computed(() =>
  props.summary.issuers.filter((issuer) => issuer.fgcExcessAmount > 0),
)

const overConcentration = computed(() =>
  props.summary.issuers.filter((issuer) => issuer.overConcentration),
)

function adjustLimit() {
  router.push({ name: 'notifications', hash: '#concentration' })
}
</script>

<template>
  <b-message
    v-for="issuer in overFgcLimit"
    :key="`fgc-${issuer.issuer}`"
    type="is-danger"
    has-icon
    :closable="false"
    class="mb-0"
    data-testid="fgc-warning"
  >
    <strong
      >{{ issuer.issuer }} passa do limite do FGC em {{ money(issuer.fgcExcessAmount) }}</strong
    >
    <br />
    Há {{ money(issuer.coveredAmount) }} cobertos pelo FGC, e a garantia vai até
    {{ money(summary.fgcLimit) }} por conglomerado.
  </b-message>

  <b-message
    v-for="issuer in overConcentration"
    :key="`concentration-${issuer.issuer}`"
    type="is-warning"
    has-icon
    :closable="false"
    class="mb-0"
    data-testid="concentration-warning"
  >
    <div
      class="is-flex is-flex-wrap-wrap is-align-items-center is-justify-content-space-between is-gap-3"
    >
      <div>
        <strong
          >{{ issuer.issuer }} concentra {{ shareText(issuer.concentrationPercentage ?? 0) }} do
          patrimônio sem cobertura do FGC</strong
        >
        <br />
        São {{ money(issuer.notCoveredAmount) }}, acima do seu alerta de
        {{ limitText(summary.concentration.limitPercentage) }} por emissor.
      </div>
      <b-button
        type="is-ghost"
        size="is-small"
        class="p-0"
        icon-right="chevron-right"
        @click="adjustLimit"
      >
        Ajustar limite
      </b-button>
    </div>
  </b-message>
</template>
