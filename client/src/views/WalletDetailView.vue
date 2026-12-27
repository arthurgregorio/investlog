<script setup lang="ts">
import { computed, onMounted, ref, useTemplateRef, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AllocationDonut from '@/components/charts/AllocationDonut.vue'
import HoldingsTable from '@/components/investments/HoldingsTable.vue'
import MoveHoldingsModal from '@/components/investments/MoveHoldingsModal.vue'
import ReinvestModal from '@/components/investments/ReinvestModal.vue'
import TransferCashModal from '@/components/wallets/TransferCashModal.vue'
import WithdrawCashModal from '@/components/wallets/WithdrawCashModal.vue'
import Card from '@/components/ui/Card.vue'
import CardBody from '@/components/ui/CardBody.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import SortMenu from '@/components/ui/SortMenu.vue'
import WalletDetailHeader from '@/components/wallets/WalletDetailHeader.vue'
import WalletDetailTabs from '@/components/wallets/WalletDetailTabs.vue'
import WalletPerformanceCard from '@/components/wallets/WalletPerformanceCard.vue'
import { holdingsApi } from '@/api/holdings'
import { useWalletActions } from '@/composables/useWalletActions'
import { useAuthStore } from '@/stores/auth'
import { useHoldingsListStore } from '@/stores/holdingsList'
import { invalidatePortfolio, reloadWhenPortfolioChanges } from '@/stores/invalidatePortfolio'
import { useWalletDetailStore } from '@/stores/walletDetail'
import { useWalletLedgerStore } from '@/stores/walletLedger'
import { WALLET_KIND_GROUPINGS } from '@/utils/allocation'
import type { HoldingRow } from '@/types'
import { DEFAULT_SORT, nextSort, sortParam, type InvestmentSort } from '@/utils/investmentSort'
import LoadError from '@/components/ui/LoadError.vue'
import { useLazyResource } from '@/composables/useLazyResource'
import { useIsPhone } from '@/composables/useIsPhone'
import { FAILURE_SHOWN_ON_SCREEN } from '@/api/errorDisplay'

const PAGE_SIZE = 10

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const isPhone = useIsPhone()
const walletDetailStore = useWalletDetailStore()
const holdingsListStore = useHoldingsListStore()
const walletLedgerStore = useWalletLedgerStore()

const walletId = computed(() => route.params.id as string)
const detail = computed(() => walletDetailStore.detail)
const holdingsTable = useTemplateRef('holdingsTable')
const moveModalOpen = ref(false)
const reinvestModalOpen = ref(false)
const transferModalOpen = ref(false)
const withdrawCashModalOpen = ref(false)
const {
  data: allocationRows,
  error: allocationFailure,
  refresh: loadAllocationRows,
  reset: resetAllocationRows,
} = useLazyResource<HoldingRow[]>(
  () => holdingsApi.findAllForReport({ walletId: walletId.value }, FAILURE_SHOWN_ON_SCREEN),
  () => [],
)
const sort = ref<InvestmentSort>({ ...DEFAULT_SORT })
const { renameWallet, confirmRemoveWallet } = useWalletActions(detail)

function loadHoldingsPage(page: number) {
  return holdingsListStore.loadKind('all', page, {
    walletId: walletId.value,
    size: PAGE_SIZE,
    sort: sortParam(sort.value),
  })
}

async function loadUnlessUnknown(loadDetail: Promise<void>, loadSections: () => unknown[]) {
  await loadDetail
  if (!walletDetailStore.notFound) await Promise.all(loadSections())
}

async function showWallet() {
  holdingsTable.value?.closeDrawer()
  moveModalOpen.value = false
  reinvestModalOpen.value = false
  transferModalOpen.value = false
  withdrawCashModalOpen.value = false
  resetAllocationRows()
  sort.value = { ...DEFAULT_SORT }
  holdingsListStore.reset()
  walletLedgerStore.reset()
  await loadUnlessUnknown(walletDetailStore.load(walletId.value), () => [
    loadAllocationRows(),
    loadHoldingsPage(0),
    walletLedgerStore.load(walletId.value, 0),
  ])
}

onMounted(showWallet)
watch(walletId, (shownWalletId) => {
  if (shownWalletId) showWallet()
})

reloadWhenPortfolioChanges(() =>
  loadUnlessUnknown(walletDetailStore.loadIfStale(), () => [
    loadAllocationRows(),
    holdingsListStore.loadIfStale(),
    walletLedgerStore.loadIfStale(),
  ]),
)

function changeSort(key: string) {
  const next = nextSort(sort.value, key)
  if (!next) return
  sort.value = next
  holdingsTable.value?.closeDrawer()
  loadHoldingsPage(0)
}

function onPositionsRelocated() {
  holdingsTable.value?.closeDrawer()
  invalidatePortfolio()
  loadHoldingsPage(0)
  walletLedgerStore.load(walletId.value, 0)
}

function retryDetail() {
  return detail.value ? walletDetailStore.loadIfStale() : showWallet()
}

function goToWallets() {
  router.push({ name: 'wallets' })
}
</script>

<template>
  <div class="page">
    <b-loading :is-full-page="false" :model-value="walletDetailStore.loading" />

    <LoadError v-if="walletDetailStore.error" @retry="retryDetail" />

    <Card v-if="walletDetailStore.notFound">
      <EmptyState icon="wallet-outline" title="Carteira não encontrada">
        <template #action>
          <b-button type="is-primary" class="mt-4" @click="goToWallets">Carteiras</b-button>
        </template>
      </EmptyState>
    </Card>

    <template v-else-if="detail">
      <div>
        <b-button type="is-ghost" icon-left="arrow-left" size="is-small" @click="goToWallets">
          Carteiras
        </b-button>
      </div>

      <WalletDetailHeader
        :detail="detail"
        :holding-rows="allocationRows"
        :is-admin="auth.isAdmin"
        @rename="renameWallet"
        @remove="confirmRemoveWallet"
        @move="moveModalOpen = true"
        @reinvest="reinvestModalOpen = true"
        @transfer="transferModalOpen = true"
        @withdraw-to-bank="withdrawCashModalOpen = true"
        @view-holdings="
          router.push({ name: 'investments', query: { filter: detail.kind, walletId: detail.id } })
        "
      />

      <WalletPerformanceCard :detail="detail" />

      <Card data-testid="allocation-card">
        <CardBody>
          <LoadError v-if="allocationFailure" @retry="loadAllocationRows" />
          <AllocationDonut
            v-else
            :rows="allocationRows"
            :currency="detail.currency"
            :groupings="WALLET_KIND_GROUPINGS[detail.kind]"
          />
        </CardBody>
      </Card>

      <WalletDetailTabs
        :wallet-id="detail.id"
        :currency="detail.currency"
        :holdings-count="holdingsListStore.totalElements"
      >
        <LoadError v-if="holdingsListStore.error" @retry="holdingsListStore.loadIfStale()" />
        <EmptyState
          v-if="
            holdingsListStore.loaded &&
            holdingsListStore.rows.length === 0 &&
            !holdingsTable?.overlayOpen
          "
          icon="wallet-outline"
          title="Nenhum investimento nesta carteira"
          text="Adicione um investimento para começar a acompanhar esta carteira."
        />
        <template
          v-else-if="
            !holdingsListStore.error ||
            holdingsListStore.rows.length > 0 ||
            holdingsTable?.overlayOpen
          "
        >
          <div v-if="isPhone" class="investments-main-head">
            <SortMenu :active-key="sort.key" :direction="sort.direction" @sort="changeSort" />
          </div>
          <HoldingsTable
            ref="holdingsTable"
            :rows="holdingsListStore.rows"
            :loading="holdingsListStore.loading"
            :page="holdingsListStore.page"
            :page-size="holdingsListStore.pageSize"
            :total-elements="holdingsListStore.totalElements"
            sortable
            :sort-key="sort.key"
            :sort-direction="sort.direction"
            :cash="detail.cash"
            :cash-currency="detail.currency"
            @sort="changeSort"
            @page-change="loadHoldingsPage"
            @position-added="invalidatePortfolio"
            @relocated="onPositionsRelocated"
            @transfer-cash="transferModalOpen = true"
            @withdraw-cash="withdrawCashModalOpen = true"
          />
        </template>
      </WalletDetailTabs>

      <MoveHoldingsModal
        v-if="moveModalOpen"
        :origin-wallet-id="detail.id"
        @moved="onPositionsRelocated"
        @close="moveModalOpen = false"
      />

      <ReinvestModal
        v-if="reinvestModalOpen"
        :wallet-id="detail.id"
        @reinvested="onPositionsRelocated"
        @close="reinvestModalOpen = false"
      />

      <TransferCashModal
        v-if="transferModalOpen"
        :wallet-id="detail.id"
        :wallet-name="detail.name"
        :currency="detail.currency"
        :cash="detail.cash"
        @transferred="onPositionsRelocated"
        @close="transferModalOpen = false"
      />

      <WithdrawCashModal
        v-if="withdrawCashModalOpen"
        :wallet-id="detail.id"
        :wallet-name="detail.name"
        :currency="detail.currency"
        :cash="detail.cash"
        @withdrawn="onPositionsRelocated"
        @close="withdrawCashModalOpen = false"
      />
    </template>
  </div>
</template>
