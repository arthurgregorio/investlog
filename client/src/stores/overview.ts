import { defineStore } from 'pinia'
import { overviewApi } from '@/api/overview'
import { useCombinedResources } from '@/composables/useCombinedResources'
import { useLazyResource } from '@/composables/useLazyResource'
import type { MonthSummary, PortfolioSummary, SeriesPoint } from '@/types'

export const useOverviewStore = defineStore('overview', () => {
  const summaryResource = useLazyResource<PortfolioSummary | null>(
    () => overviewApi.getSummary(),
    () => null,
  )
  const seriesResource = useLazyResource<SeriesPoint[]>(
    () => overviewApi.getSeries(),
    () => [],
  )
  const monthResource = useLazyResource<MonthSummary | null>(
    () => overviewApi.getMonth(),
    () => null,
  )
  const { loaded, loading, error, load, revalidate, refresh, invalidate, reset } =
    useCombinedResources([summaryResource, seriesResource, monthResource])

  return {
    summary: summaryResource.data,
    series: seriesResource.data,
    month: monthResource.data,
    loaded,
    loading,
    error,
    load,
    loadSummary: summaryResource.load,
    revalidate,
    revalidateSummary: summaryResource.revalidate,
    refresh,
    invalidate,
    reset,
  }
})
