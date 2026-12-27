import { apiClient } from './client'
import type { FixedIncomeSummary } from '@/types'

export const fixedIncomeApi = {
  find(): Promise<FixedIncomeSummary> {
    return apiClient.get<FixedIncomeSummary>('/fixed-income').then((response) => response.data)
  },
}
