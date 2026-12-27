import { defineStore } from 'pinia'
import { resultsApi } from '@/api/results'
import { useLazyResource } from '@/composables/useLazyResource'
import { usePagedResource } from '@/composables/usePagedResource'
import type { ResultRow, ResultSummary } from '@/types'

const DEFAULT_PAGE_SIZE = 20

export const useResultsStore = defineStore('results', () => {
  const withdrawals = usePagedResource<ResultRow, null>(
    ({ page, size }) => resultsApi.findAll({ page, size, resultType: 'WITHDRAWAL' }),
    { pageSize: DEFAULT_PAGE_SIZE, initialFilters: () => null },
  )
  const summaryResource = useLazyResource<ResultSummary | null>(
    () => resultsApi.getSummary(),
    () => null,
  )

  function load(pageNumber = 0, size = withdrawals.pageSize.value) {
    return withdrawals.revalidate({ page: pageNumber, size })
  }

  function invalidate() {
    withdrawals.invalidate()
    summaryResource.invalidate()
  }

  function reset() {
    withdrawals.reset()
    summaryResource.reset()
  }

  return {
    rows: withdrawals.rows,
    page: withdrawals.page,
    pageSize: withdrawals.pageSize,
    totalElements: withdrawals.totalElements,
    totalPages: withdrawals.totalPages,
    loading: withdrawals.loading,
    loaded: withdrawals.loaded,
    error: withdrawals.error,
    summary: summaryResource.data,
    summaryLoading: summaryResource.loading,
    summaryError: summaryResource.error,
    load,
    loadIfStale: () => withdrawals.load(),
    loadSummary: summaryResource.revalidate,
    loadSummaryIfStale: summaryResource.load,
    refresh: () => withdrawals.refresh(),
    invalidate,
    reset,
  }
})
