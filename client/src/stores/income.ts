import { defineStore } from 'pinia'
import { incomeApi } from '@/api/income'
import { usePagedResource } from '@/composables/usePagedResource'
import type { IncomeRow } from '@/types'

const DEFAULT_PAGE_SIZE = 10

export const useIncomeStore = defineStore('income', () => {
  const {
    rows,
    page,
    pageSize,
    totalElements,
    loaded,
    loading,
    error,
    load: loadIfStale,
    revalidate,
    refresh,
    invalidate,
    reset,
  } = usePagedResource<IncomeRow, null>(
    ({ page: pageNumber, size }) => incomeApi.findAll({ page: pageNumber, size }),
    { pageSize: DEFAULT_PAGE_SIZE, initialFilters: () => null },
  )

  function load(pageNumber = 0, size = pageSize.value) {
    return revalidate({ page: pageNumber, size })
  }

  return {
    rows,
    page,
    pageSize,
    totalElements,
    loading,
    loaded,
    error,
    load,
    loadIfStale,
    refresh: () => refresh(),
    invalidate,
    reset,
  }
})
