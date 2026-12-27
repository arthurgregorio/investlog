import { apiClient } from './client'
import type { FixedIncomeSummary } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'

export const fixedIncomeApi = {
  find(): Promise<FixedIncomeSummary> {
    return apiClient
      .get<FixedIncomeSummary>('/fixed-income', FAILURE_SHOWN_ON_SCREEN)
      .then((response) => response.data)
  },
}
