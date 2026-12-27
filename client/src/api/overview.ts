import { apiClient } from './client'
import type { MonthSummary, PortfolioSummary, SeriesPoint } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'

export const overviewApi = {
  getSummary(): Promise<PortfolioSummary> {
    return apiClient.get<PortfolioSummary>('/overview').then((r) => r.data)
  },

  getSeries(): Promise<SeriesPoint[]> {
    return apiClient
      .get<SeriesPoint[]>('/overview/series', FAILURE_SHOWN_ON_SCREEN)
      .then((r) => r.data)
  },

  getMonth(): Promise<MonthSummary> {
    return apiClient
      .get<MonthSummary>('/overview/month', FAILURE_SHOWN_ON_SCREEN)
      .then((r) => r.data)
  },
}
