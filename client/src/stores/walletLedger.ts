import { defineStore } from 'pinia'
import { computed } from 'vue'
import { walletLedgerApi } from '@/api/walletLedger'
import { usePagedResource } from '@/composables/usePagedResource'
import type { WalletLedgerEntry } from '@/types'

const DEFAULT_PAGE_SIZE = 10

export const useWalletLedgerStore = defineStore('walletLedger', () => {
  const ledger = usePagedResource<WalletLedgerEntry, string | null>(
    ({ filters: targetWalletId, page, size }) =>
      walletLedgerApi.findAll(targetWalletId!, { page, size }),
    { pageSize: DEFAULT_PAGE_SIZE, initialFilters: () => null },
  )

  const walletId = computed(() => ledger.filters.value)

  async function load(targetWalletId: string, pageNumber = 0) {
    await ledger.revalidate({ filters: targetWalletId, page: pageNumber })
  }

  async function loadIfStale() {
    if (walletId.value) await ledger.load()
  }

  async function refresh() {
    if (walletId.value) await ledger.refresh()
  }

  return {
    rows: ledger.rows,
    walletId,
    page: ledger.page,
    pageSize: ledger.pageSize,
    totalElements: ledger.totalElements,
    loading: ledger.loading,
    loaded: ledger.loaded,
    error: ledger.error,
    load,
    loadIfStale,
    refresh,
    invalidate: ledger.invalidate,
    reset: ledger.reset,
  }
})
