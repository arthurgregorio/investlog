<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Card from '@/components/ui/Card.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import KpiCard from '@/components/ui/KpiCard.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import TablePagination from '@/components/ui/TablePagination.vue'
import IncomeModal from '@/components/investments/IncomeModal.vue'
import IncomeTable from '@/components/investments/IncomeTable.vue'
import ReinvestmentsTable from '@/components/investments/ReinvestmentsTable.vue'
import WithdrawalsTable from '@/components/investments/WithdrawalsTable.vue'
import { invalidatePortfolio, reloadWhenPortfolioChanges } from '@/stores/invalidatePortfolio'
import { useResultsStore } from '@/stores/results'
import { useIncomeStore } from '@/stores/income'
import { incomeApi } from '@/api/income'
import { useToast } from 'buefy'
import { safeHtml, useConfirmDialog } from '@/composables/useConfirmDialog'
import { useReinvestmentsStore } from '@/stores/reinvestments'
import { fmt } from '@/composables/useFormat'
import type { IncomeRow } from '@/types'
import LoadError from '@/components/ui/LoadError.vue'

const REINVESTMENTS_PAGE_SIZE = 10
const WITHDRAWALS_PAGE_SIZE = 10
const INCOME_PAGE_SIZE = 10

const resultsStore = useResultsStore()
const reinvestmentsStore = useReinvestmentsStore()
const incomeStore = useIncomeStore()
const toast = useToast()
const router = useRouter()
const { confirm } = useConfirmDialog()

const editing = ref<IncomeRow | null>(null)

onMounted(() => {
  Promise.all([
    resultsStore.loadSummary(),
    reinvestmentsStore.load(0, REINVESTMENTS_PAGE_SIZE),
    resultsStore.load(0, WITHDRAWALS_PAGE_SIZE),
    incomeStore.load(0, INCOME_PAGE_SIZE),
  ])
})

reloadWhenPortfolioChanges(() =>
  Promise.all([
    resultsStore.loadSummaryIfStale(),
    reinvestmentsStore.loadIfStale(),
    resultsStore.loadIfStale(),
    incomeStore.loadIfStale(),
  ]),
)

function onPageChange(page: number) {
  reinvestmentsStore.load(page, REINVESTMENTS_PAGE_SIZE)
}

function onWithdrawalsPageChange(page: number) {
  resultsStore.load(page, WITHDRAWALS_PAGE_SIZE)
}

function onIncomePageChange(page: number) {
  incomeStore.load(page, INCOME_PAGE_SIZE)
}

function openIncomeEntry() {
  router.push({ name: 'income-entry' })
}

function removeIncome(income: IncomeRow) {
  confirm({
    title: 'Remover provento',
    message: safeHtml`Esta ação <strong>não pode ser desfeita</strong>.`,
    confirmText: 'Remover',
    onConfirm: async () => {
      try {
        await incomeApi.remove(income.walletId, income.holdingId, income.id)
      } catch {
        return
      }
      toast.open({ message: 'Provento removido.', type: 'is-success' })
      invalidatePortfolio()
    },
  })
}

const summary = computed(() => resultsStore.summary)
const currency = computed(() => summary.value?.displayCurrency ?? 'BRL')
const hasResults = computed(
  () => (summary.value?.exitCount ?? 0) > 0 || (summary.value?.totalIncome ?? 0) > 0,
)
const exitsFoot = computed(() => {
  const count = summary.value?.exitCount ?? 0
  const netReceived = fmt.money(summary.value?.totalNetReceived ?? 0, currency.value, {
    compact: true,
  })
  return `${count} ${count === 1 ? 'saída' : 'saídas'} · ${netReceived} líquidos`
})
const loading = computed(
  () =>
    resultsStore.summaryLoading ||
    reinvestmentsStore.loading ||
    resultsStore.loading ||
    incomeStore.loading,
)
const profitClass = computed(() =>
  (summary.value?.totalProfit ?? 0) >= 0 ? 'has-text-success' : 'has-text-danger',
)
</script>

<template>
  <div class="page">
    <b-loading :is-full-page="false" :model-value="loading" />

    <PageHeader
      title="Resultados"
      description="O que já foi resgatado e recebido, o lucro realizado e os custos"
    >
      <b-button
        type="is-primary"
        icon-left="plus"
        data-testid="register-income"
        @click="openIncomeEntry"
      >
        Registrar proventos
      </b-button>
    </PageHeader>

    <LoadError v-if="resultsStore.summaryError" @retry="resultsStore.loadSummaryIfStale()" />

    <template v-else-if="summary">
      <Card v-if="!hasResults" data-testid="results-empty">
        <div class="p-4">
          <EmptyState
            icon="cash-multiple"
            title="Nenhum resultado realizado ainda"
            text="Resgates, reinvestimentos e proventos aparecem aqui depois de registrados."
          >
            <template #action>
              <b-button type="is-primary" @click="router.push({ name: 'wallets' })"
                >Ir para as carteiras</b-button
              >
            </template>
          </EmptyState>
        </div>
      </Card>

      <template v-else>
        <div class="fixed-grid has-5-cols has-1-cols-mobile">
          <div class="grid">
            <div class="cell">
              <KpiCard
                data-testid="kpi"
                label="Total resgatado"
                :value="fmt.money(summary.totalWithdrawn, currency, { compact: true })"
                value-test-id="kpi-withdrawn"
              >
                <template #foot>
                  <span class="kpi-sub" data-testid="kpi-exits">{{ exitsFoot }}</span>
                </template>
              </KpiCard>
            </div>
            <div class="cell">
              <KpiCard
                data-testid="kpi"
                label="Proventos recebidos"
                :value="fmt.money(summary.totalIncome, currency, { compact: true })"
                value-test-id="kpi-income"
              >
                <template #foot>
                  <span class="kpi-sub">já somados ao lucro realizado</span>
                </template>
              </KpiCard>
            </div>
            <div class="cell">
              <KpiCard
                data-testid="kpi"
                label="Lucro realizado"
                :value="fmt.moneySigned(summary.totalProfit, currency, { compact: true })"
                :value-class="profitClass"
                value-test-id="kpi-profit"
              >
                <template #foot><span class="kpi-sub">de saídas e proventos</span></template>
              </KpiCard>
            </div>
            <div class="cell">
              <KpiCard
                data-testid="kpi"
                label="Taxas pagas"
                :value="fmt.money(summary.totalFees, currency, { compact: true })"
                value-test-id="kpi-fees"
              >
                <template #foot><span class="kpi-sub">corretagem e custos</span></template>
              </KpiCard>
            </div>
            <div class="cell">
              <KpiCard
                data-testid="kpi"
                label="Impostos pagos"
                :value="fmt.money(summary.totalTaxes, currency, { compact: true })"
                value-test-id="kpi-taxes"
              >
                <template #foot><span class="kpi-sub">nas saídas e nos proventos</span></template>
              </KpiCard>
            </div>
          </div>
        </div>

        <Card class="table-card" data-testid="income">
          <div class="px-5 pt-4">
            <div class="chart-title">Proventos</div>
            <div class="is-size-7 has-text-grey mt-1">Do mais recente para o mais antigo</div>
          </div>
          <LoadError v-if="incomeStore.error" @retry="incomeStore.loadIfStale()" />
          <div v-else-if="incomeStore.rows.length > 0" class="table-wrap">
            <IncomeTable :rows="incomeStore.rows" @edit="editing = $event" @remove="removeIncome" />
            <TablePagination
              :page="incomeStore.page"
              :page-size="incomeStore.pageSize"
              :total-elements="incomeStore.totalElements"
              @page-change="onIncomePageChange"
            />
          </div>
          <div v-else-if="incomeStore.loaded" class="p-4">
            <EmptyState
              icon="hand-coin-outline"
              title="Nenhum provento"
              text="Dividendos, JCP e rendimentos das suas ações aparecem aqui depois de registrados."
            >
              <template #action>
                <b-button type="is-primary" icon-left="plus" @click="openIncomeEntry"
                  >Registrar proventos</b-button
                >
              </template>
            </EmptyState>
          </div>
        </Card>

        <Card class="table-card" data-testid="reinvestments">
          <div class="px-5 pt-4">
            <div class="chart-title">Reinvestimentos</div>
            <div class="is-size-7 has-text-grey mt-1">Do mais recente para o mais antigo</div>
          </div>
          <LoadError v-if="reinvestmentsStore.error" @retry="reinvestmentsStore.loadIfStale()" />
          <div v-else-if="reinvestmentsStore.rows.length > 0" class="table-wrap">
            <ReinvestmentsTable :rows="reinvestmentsStore.rows" />
            <TablePagination
              :page="reinvestmentsStore.page"
              :page-size="reinvestmentsStore.pageSize"
              :total-elements="reinvestmentsStore.totalElements"
              @page-change="onPageChange"
            />
          </div>
          <div v-else-if="reinvestmentsStore.loaded" class="p-4">
            <EmptyState
              icon="swap-horizontal"
              title="Nenhum reinvestimento"
              text="Reinvestimentos de um investimento em outro aparecem aqui."
            />
          </div>
        </Card>

        <Card class="table-card" data-testid="withdrawals">
          <div class="px-5 pt-4">
            <div class="chart-title">Resgates</div>
            <div class="is-size-7 has-text-grey mt-1">Do mais recente para o mais antigo</div>
          </div>
          <LoadError v-if="resultsStore.error" @retry="resultsStore.loadIfStale()" />
          <div v-else-if="resultsStore.rows.length > 0" class="table-wrap">
            <WithdrawalsTable :rows="resultsStore.rows" />
            <TablePagination
              :page="resultsStore.page"
              :page-size="resultsStore.pageSize"
              :total-elements="resultsStore.totalElements"
              @page-change="onWithdrawalsPageChange"
            />
          </div>
          <div v-else-if="resultsStore.loaded" class="p-4">
            <EmptyState
              icon="cash-minus"
              title="Nenhum resgate"
              text="Resgates de investimentos aparecem aqui depois de registrados."
            />
          </div>
        </Card>
      </template>
    </template>

    <IncomeModal
      v-if="editing"
      :wallet-id="editing.walletId"
      :holding-id="editing.holdingId"
      :wallet-name="editing.walletName"
      :currency="editing.walletCurrency"
      :holding-label="editing.ticker"
      :entry="editing"
      @saved="invalidatePortfolio"
      @close="editing = null"
    />
  </div>
</template>
