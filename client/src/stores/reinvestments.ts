import { defineStore } from 'pinia'
import { reinvestmentsApi, type ReinvestmentPayload } from '@/api/reinvestments'
import { usePagedResource } from '@/composables/usePagedResource'
import type { ReinvestmentRow } from '@/types'

const DEFAULT_PAGE_SIZE = 20

export const useReinvestmentsStore = defineStore('reinvestments', () => {
  const {
    rows,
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
  } = usePagedResource<ReinvestmentRow, null>(
    ({ page: pageNumber, size }) => reinvestmentsApi.findAll({ page: pageNumber, size }),
    { pageSize: DEFAULT_PAGE_SIZE, initialFilters: () => null },
  )

  function load(pageNumber = 0, size = pageSize.value) {
    return revalidate({ page: pageNumber, size })
  }

  async function reinvest(payload: ReinvestmentPayload) {
    await reinvestmentsApi.reinvest(payload)
    if (loaded.value) {
      await refresh({ page: 0 })
    }
  }

  return {
    rows,
    page,
    pageSize,
    totalElements,
    totalPages,
    loading,
    loaded,
    error,
    load,
    loadIfStale,
    invalidate,
    reinvest,
    reset,
  }
})
