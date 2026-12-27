import { defineStore } from 'pinia'
import { computed } from 'vue'
import { holdingsApi } from '@/api/holdings'
import { usePagedResource } from '@/composables/usePagedResource'
import type { HoldingRow, WalletKind } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from '@/api/errorDisplay'

type KindFilter = 'all' | WalletKind

export interface HoldingsListOptions {
  typeLabel?: string | string[]
  walletId?: string | string[]
  search?: string
  sort?: string
  hideFrozen?: boolean
  size?: number
}

type HoldingsListFilters = Omit<HoldingsListOptions, 'size'> & { kind: KindFilter }

const DEFAULT_PAGE_SIZE = 20

export const useHoldingsListStore = defineStore('holdingsList', () => {
  const {
    rows,
    filters,
    page,
    pageSize,
    totalElements,
    totalPages,
    loaded,
    loading,
    error,
    load: loadIfStale,
    revalidate,
    refresh,
    invalidate,
    reset,
  } = usePagedResource<HoldingRow, HoldingsListFilters>(
    ({ filters: { kind, ...options }, page: pageNumber, size }) =>
      holdingsApi.findAll(
        {
          ...options,
          kind: kind === 'all' ? undefined : kind,
          page: pageNumber,
          size,
        },
        FAILURE_SHOWN_ON_SCREEN,
      ),
    { pageSize: DEFAULT_PAGE_SIZE, initialFilters: () => ({ kind: 'all' }) },
  )

  const currentKind = computed(() => filters.value.kind)

  function loadKind(
    kind: KindFilter,
    pageNumber = 0,
    { size = DEFAULT_PAGE_SIZE, ...options }: HoldingsListOptions = {},
  ) {
    return revalidate({ filters: { kind, ...options }, page: pageNumber, size })
  }

  return {
    rows,
    currentKind,
    page,
    pageSize,
    totalElements,
    totalPages,
    loading,
    loaded,
    error,
    loadKind,
    loadIfStale,
    refresh,
    invalidate,
    reset,
  }
})
