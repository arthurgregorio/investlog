import { computed, ref, toValue, type MaybeRefOrGetter } from 'vue'
import { useToast } from 'buefy'
import { safeHtml, useConfirmDialog } from '@/composables/useConfirmDialog'
import { holdingsApi, type LedgerPageParams } from '@/api/holdings'
import { incomeApi } from '@/api/income'
import { resultsApi } from '@/api/results'
import { LEDGER_PAGE_SIZE, toLedgerRow } from '@/utils/holdingLedger'
import type { HoldingDetail, HoldingLedgerEntry, HoldingRow, Slice, WalletKind } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN, type ErrorDisplay } from '@/api/errorDisplay'

interface HoldingKindOperations {
  fetch: (walletId: string, holdingId: string, display?: ErrorDisplay) => Promise<HoldingDetail>
  fetchLedger: (
    walletId: string,
    holdingId: string,
    params: LedgerPageParams,
    display?: ErrorDisplay,
  ) => Promise<Slice<HoldingLedgerEntry>>
  setFrozen: (walletId: string, holdingId: string, frozen: boolean) => Promise<unknown>
  removeHolding: (walletId: string, holdingId: string) => Promise<void>
  removeEntry: (walletId: string, holdingId: string, entryId: string) => Promise<void>
  removeWithdrawal: (walletId: string, holdingId: string, resultId: string) => Promise<void>
}

interface HoldingKindCopy {
  removeEntryTitle: string
  entryRemoved: string
  removeWithdrawalTitle: string
  withdrawalRemoved: string
}

export const HOLDING_KIND_OPERATIONS: Record<WalletKind, HoldingKindOperations> = {
  STOCKS: {
    fetch: (walletId, holdingId, display) =>
      holdingsApi.getStockHolding(walletId, holdingId, display),
    fetchLedger: (walletId, holdingId, params, display) =>
      holdingsApi.getStockLedger(walletId, holdingId, params, display),
    setFrozen: (walletId, holdingId, frozen) =>
      holdingsApi.updateStockHolding(walletId, holdingId, { frozen }),
    removeHolding: (walletId, holdingId) => holdingsApi.deleteStockHolding(walletId, holdingId),
    removeEntry: (walletId, holdingId, entryId) =>
      holdingsApi.deleteStockLot(walletId, holdingId, entryId),
    removeWithdrawal: (walletId, holdingId, resultId) =>
      resultsApi.deleteStockWithdrawal(walletId, holdingId, resultId),
  },
  CRYPTO: {
    fetch: (walletId, holdingId, display) =>
      holdingsApi.getCryptoHolding(walletId, holdingId, display),
    fetchLedger: (walletId, holdingId, params, display) =>
      holdingsApi.getCryptoLedger(walletId, holdingId, params, display),
    setFrozen: (walletId, holdingId, frozen) =>
      holdingsApi.updateCryptoHolding(walletId, holdingId, { frozen }),
    removeHolding: (walletId, holdingId) => holdingsApi.deleteCryptoHolding(walletId, holdingId),
    removeEntry: (walletId, holdingId, entryId) =>
      holdingsApi.deleteCryptoLot(walletId, holdingId, entryId),
    removeWithdrawal: (walletId, holdingId, resultId) =>
      resultsApi.deleteCryptoWithdrawal(walletId, holdingId, resultId),
  },
  FUNDS: {
    fetch: (walletId, holdingId, display) =>
      holdingsApi.getFundHolding(walletId, holdingId, display),
    fetchLedger: (walletId, holdingId, params, display) =>
      holdingsApi.getFundLedger(walletId, holdingId, params, display),
    setFrozen: (walletId, holdingId, frozen) =>
      holdingsApi.updateFundHolding(walletId, holdingId, { frozen }),
    removeHolding: (walletId, holdingId) => holdingsApi.deleteFundHolding(walletId, holdingId),
    removeEntry: (walletId, holdingId, entryId) =>
      holdingsApi.deleteFundContribution(walletId, holdingId, entryId),
    removeWithdrawal: (walletId, holdingId, resultId) =>
      resultsApi.deleteFundWithdrawal(walletId, holdingId, resultId),
  },
}

const PURCHASE_COPY: HoldingKindCopy = {
  removeEntryTitle: 'Remover compra',
  entryRemoved: 'Compra removida.',
  removeWithdrawalTitle: 'Desfazer venda',
  withdrawalRemoved: 'Venda desfeita.',
}

const HOLDING_KIND_COPY: Record<WalletKind, HoldingKindCopy> = {
  STOCKS: PURCHASE_COPY,
  CRYPTO: PURCHASE_COPY,
  FUNDS: {
    removeEntryTitle: 'Remover aporte',
    entryRemoved: 'Aporte removido.',
    removeWithdrawalTitle: 'Desfazer resgate',
    withdrawalRemoved: 'Resgate desfeito.',
  },
}

const IRREVERSIBLE = safeHtml`Esta ação <strong>não pode ser desfeita</strong>.`

export interface HoldingDetailCallbacks {
  onChanged: () => void
  onRemoved: () => void
}

export function useHoldingDetail(
  row: MaybeRefOrGetter<HoldingRow>,
  { onChanged, onRemoved }: HoldingDetailCallbacks,
) {
  const toast = useToast()
  const { confirm } = useConfirmDialog()

  const detail = ref<HoldingDetail | null>(null)
  const loading = ref(false)
  const loadFailed = ref(false)
  const isFund = computed(() => toValue(row).kind === 'FUNDS')

  const entries = ref<HoldingLedgerEntry[]>([])
  const ledger = computed(() => entries.value.map(toLedgerRow))
  const hasMore = ref(false)
  const loadingPage = ref(false)
  const pageFailed = ref(false)
  let loadedPages = 0
  let generation = 0
  let reloading = false

  function target() {
    const { kind, walletId, id } = toValue(row)
    return {
      operations: HOLDING_KIND_OPERATIONS[kind],
      copy: HOLDING_KIND_COPY[kind],
      walletId,
      id,
    }
  }

  async function reload(display?: ErrorDisplay) {
    const { operations, walletId, id } = target()
    const size = Math.max(loadedPages, 1) * LEDGER_PAGE_SIZE
    const requested = ++generation
    reloading = true
    try {
      const [holding, slice] = await Promise.all([
        operations.fetch(walletId, id, display),
        operations.fetchLedger(walletId, id, { page: 0, size }, display),
      ])
      if (requested !== generation) return
      detail.value = holding
      entries.value = slice.content
      hasMore.value = !slice.last
      pageFailed.value = false
      loadFailed.value = false
      loadedPages = Math.ceil(slice.content.length / LEDGER_PAGE_SIZE)
    } finally {
      if (requested === generation) reloading = false
    }
  }

  async function loadMore() {
    if (loadingPage.value || reloading || !hasMore.value) return
    const { operations, walletId, id } = target()
    const requested = generation
    loadingPage.value = true
    pageFailed.value = false
    try {
      const slice = await operations.fetchLedger(walletId, id, {
        page: loadedPages,
        size: LEDGER_PAGE_SIZE,
      })
      if (requested !== generation) return
      entries.value = [...entries.value, ...slice.content]
      hasMore.value = !slice.last
      loadedPages = slice.number + 1
    } catch {
      if (requested === generation) pageFailed.value = true
    } finally {
      loadingPage.value = false
    }
  }

  async function load() {
    loading.value = true
    loadFailed.value = false
    try {
      await reload(FAILURE_SHOWN_ON_SCREEN)
    } catch {
      loadFailed.value = true
    } finally {
      loading.value = false
    }
  }

  async function refresh() {
    onChanged()
    await reload()
  }

  function success(message: string) {
    toast.open({ message, type: 'is-success' })
  }

  async function toggleFrozen() {
    const { operations, walletId, id } = target()
    const frozen = !toValue(row).frozen
    await operations.setFrozen(walletId, id, frozen)
    success(frozen ? 'Investimento congelado.' : 'Investimento descongelado.')
    await refresh()
  }

  function confirmRemoveHolding() {
    const { operations, walletId, id } = target()
    confirm({
      title: 'Remover investimento',
      message: IRREVERSIBLE,
      confirmText: 'Remover',
      onConfirm: async () => {
        await operations.removeHolding(walletId, id)
        onChanged()
        onRemoved()
      },
    })
  }

  function confirmRemoveEntry(entryId: string) {
    const { operations, copy, walletId, id } = target()
    confirm({
      title: copy.removeEntryTitle,
      message: IRREVERSIBLE,
      confirmText: 'Remover',
      onConfirm: async () => {
        await operations.removeEntry(walletId, id, entryId)
        success(copy.entryRemoved)
        await refresh()
      },
    })
  }

  function confirmRemoveWithdrawal(resultId: string) {
    const { operations, copy, walletId, id } = target()
    confirm({
      title: copy.removeWithdrawalTitle,
      message: IRREVERSIBLE,
      confirmText: 'Desfazer',
      onConfirm: async () => {
        try {
          await operations.removeWithdrawal(walletId, id, resultId)
          success(copy.withdrawalRemoved)
          await refresh()
        } catch {
          // The api client's interceptor already toasts the server's rejection
          // (e.g. "Apenas o resgate mais recente pode ser desfeito.").
        }
      },
    })
  }

  function confirmRemoveIncome(incomeId: string) {
    const { walletId, id } = target()
    confirm({
      title: 'Remover provento',
      message: IRREVERSIBLE,
      confirmText: 'Remover',
      onConfirm: async () => {
        try {
          await incomeApi.remove(walletId, id, incomeId)
        } catch {
          return
        }
        success('Provento removido.')
        await refresh()
      },
    })
  }

  return {
    detail,
    loading,
    isFund,
    entries,
    ledger,
    hasMore,
    loadingPage,
    pageFailed,
    loadFailed,
    load,
    loadMore,
    refresh,
    toggleFrozen,
    confirmRemoveHolding,
    confirmRemoveEntry,
    confirmRemoveWithdrawal,
    confirmRemoveIncome,
  }
}
