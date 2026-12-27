<script setup lang="ts">
import { computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import Card from '@/components/ui/Card.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import LoadError from '@/components/ui/LoadError.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import FixedIncomeKpis from '@/components/fixed-income/FixedIncomeKpis.vue'
import IssuerExposureTable from '@/components/fixed-income/IssuerExposureTable.vue'
import IssuerWarnings from '@/components/fixed-income/IssuerWarnings.vue'
import MaturityLadder from '@/components/fixed-income/MaturityLadder.vue'
import { useFixedIncomeStore } from '@/stores/fixedIncome'
import { reloadWhenPortfolioChanges } from '@/stores/invalidatePortfolio'

const fixedIncomeStore = useFixedIncomeStore()
const router = useRouter()

onMounted(() => {
  fixedIncomeStore.revalidate()
})

reloadWhenPortfolioChanges(() => fixedIncomeStore.load())

const summary = computed(() => fixedIncomeStore.summary)
const hasIssuers = computed(() => (summary.value?.withIssuer.fundCount ?? 0) > 0)
const hasMaturities = computed(
  () => summary.value?.funds.some((fund) => fund.maturityDate) ?? false,
)

function openInvestments() {
  router.push({ name: 'investments' })
}
</script>

<template>
  <div class="page">
    <b-loading :is-full-page="false" :model-value="fixedIncomeStore.loading" />

    <PageHeader title="Renda fixa" description="Quem deve o seu dinheiro e quando ele volta" />

    <LoadError v-if="fixedIncomeStore.error && !summary" @retry="fixedIncomeStore.revalidate()" />

    <template v-else-if="summary">
      <FixedIncomeKpis v-if="hasIssuers || hasMaturities" :summary="summary" />

      <IssuerWarnings :summary="summary" />

      <IssuerExposureTable v-if="hasIssuers" :summary="summary" />
      <Card v-else data-testid="no-issuers">
        <div class="p-4">
          <EmptyState
            icon="bank-outline"
            title="Nenhum emissor informado"
            text="Informe o emissor nos seus fundos de renda fixa para ver quanto está com cada instituição e o que passa do limite do FGC."
          >
            <template #action>
              <b-button
                type="is-primary"
                icon-left="layers-outline"
                class="mt-4"
                @click="openInvestments"
              >
                Ir para os investimentos
              </b-button>
            </template>
          </EmptyState>
        </div>
      </Card>

      <MaturityLadder v-if="hasMaturities" :summary="summary" />
      <Card v-else data-testid="no-maturities">
        <div class="p-4">
          <EmptyState
            icon="calendar-blank-outline"
            title="Nenhum vencimento informado"
            text="Os fundos com data de vencimento aparecem aqui, ano a ano."
          >
            <template #action>
              <b-button
                type="is-primary"
                icon-left="layers-outline"
                class="mt-4"
                @click="openInvestments"
              >
                Ir para os investimentos
              </b-button>
            </template>
          </EmptyState>
        </div>
      </Card>
    </template>
  </div>
</template>
