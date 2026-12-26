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
import WalletDetailHeader from '@/components/wallets/WalletDetailHeader.vue'
import WalletDetailTabs from '@/components/wallets/WalletDetailTabs.vue'
import WalletPerformanceCard from '@/components/wallets/WalletPerformanceCard.vue'
import { holdingsApi } from '@/api/holdings'
import { useWalletActions } from '@/composables/useWalletActions'
import { useAuthStore } from '@/stores/auth'
import { useHoldingsListStore } from '@/stores/holdingsList'
import { useWalletDetailStore } from '@/stores/walletDetail'
import { useWalletLedgerStore } from '@/stores/walletLedger'
import { useWalletsStore } from '@/stores/wallets'
import { WALLET_KIND_GROUPINGS } from '@/utils/allocation'
import type { HoldingRow } from '@/types'
import { DEFAULT_SORT, nextSort, sortParam, type InvestmentSort } from '@/utils/investmentSort'

const PAGE_SIZE = 10

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const walletDetailStore = useWalletDetailStore()
const walletsStore = useWalletsStore()
const holdingsListStore = useHoldingsListStore()
const walletLedgerStore = useWalletLedgerStore()

const walletId = computed(() => route.params.id as string)
const detail = computed(() => walletDetailStore.detail)
const holdingsTable = useTemplateRef('holdingsTable')
const moveModalOpen = ref(false)
const reinvestModalOpen = ref(false)
const transferModalOpen = ref(false)
const withdrawCashModalOpen = ref(false)
const allocationRows = ref<HoldingRow[]>([])
const sort = ref<InvestmentSort>({ ...DEFAULT_SORT })
const { renameWallet, confirmRemoveWallet } = useWalletActions(detail)

async function loadAllocationRows() {
  const requestedWalletId = walletId.value
  const rows = await holdingsApi.findAllForReport({ walletId: requestedWalletId })
  if (requestedWalletId === walletId.value) allocationRows.value = rows
}

async function loadAll() {
  holdingsTable.value?.closeDrawer()
  await walletDetailStore.load(walletId.value)
  if (walletDetailStore.notFound) return
  await Promise.all([
    loadAllocationRows(),
    loadHoldingsPage(0),
    walletLedgerStore.load(walletId.value, 0),
  ])
}

onMounted(loadAll)
watch(walletId, loadAll)

function loadHoldingsPage(page: number) {
  return holdingsListStore.loadKind('all', page, {
    walletId: walletId.value,
    size: PAGE_SIZE,
    sort: sortParam(sort.value),
  })
}

function changeSort(key: string) {
  const next = nextSort(sort.value, key)
  if (!next) return
  sort.value = next
  holdingsTable.value?.closeDrawer()
  loadHoldingsPage(0)
}

async function onPositionsChanged() {
  await Promise.all([loadAll(), walletsStore.refresh()])
}

function goToWallets() {
  router.push({ name: 'wallets' })
}
</script>

<template>
  <div class="page">
    <b-loading :is-full-page="false" :model-value="walletDetailStore.loading" />

    <Card v-if="walletDetailStore.notFound" class="mb-0">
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

      <Card class="mb-0" data-testid="allocation-card">
        <CardBody>
          <AllocationDonut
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
        <EmptyState
          v-if="holdingsListStore.loaded && holdingsListStore.rows.length === 0"
          icon="wallet-outline"
          title="Nenhum investimento nesta carteira"
          text="Adicione um investimento para começar a acompanhar esta carteira."
        />
        <HoldingsTable
          v-else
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
          @holding-changed="loadAll"
          @position-added="loadAll"
          @relocated="onPositionsChanged"
          @transfer-cash="transferModalOpen = true"
          @withdraw-cash="withdrawCashModalOpen = true"
        />
      </WalletDetailTabs>

      <MoveHoldingsModal
        v-if="moveModalOpen"
        :origin-wallet-id="detail.id"
        @moved="onPositionsChanged"
        @close="moveModalOpen = false"
      />

      <ReinvestModal
        v-if="reinvestModalOpen"
        :wallet-id="detail.id"
        @reinvested="onPositionsChanged"
        @close="reinvestModalOpen = false"
      />

      <TransferCashModal
        v-if="transferModalOpen"
        :wallet-id="detail.id"
        :wallet-name="detail.name"
        :currency="detail.currency"
        :cash="detail.cash"
        @transferred="onPositionsChanged"
        @close="transferModalOpen = false"
      />

      <WithdrawCashModal
        v-if="withdrawCashModalOpen"
        :wallet-id="detail.id"
        :wallet-name="detail.name"
        :currency="detail.currency"
        :cash="detail.cash"
        @withdrawn="onPositionsChanged"
        @close="withdrawCashModalOpen = false"
      />
    </template>
  </div>
</template>
