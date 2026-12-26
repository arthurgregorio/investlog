import { apiClient } from './client'
import type { IncomeHolding, IncomePayment, IncomeRow, IncomeValues, PagedResponse } from '@/types'

const REFUSAL_SHOWN_IN_FORM = { inlineErrorStatuses: [400, 409] }

function holdingIncomeUrl(walletId: string, holdingId: string): string {
  return `/wallets/${walletId}/stock-holdings/${holdingId}/income`
}

export const incomeApi = {
  findAll(params: { page?: number; size?: number } = {}): Promise<PagedResponse<IncomeRow>> {
    return apiClient.get<PagedResponse<IncomeRow>>('/income', { params }).then((r) => r.data)
  },

  findHoldings(): Promise<IncomeHolding[]> {
    return apiClient.get<IncomeHolding[]>('/income/holdings').then((r) => r.data)
  },

  create(walletId: string, holdingId: string, values: IncomeValues): Promise<void> {
    return apiClient
      .post(holdingIncomeUrl(walletId, holdingId), values, REFUSAL_SHOWN_IN_FORM)
      .then(() => undefined)
  },

  createMany(payments: IncomePayment[]): Promise<void> {
    return apiClient.post('/income', { payments }, REFUSAL_SHOWN_IN_FORM).then(() => undefined)
  },

  update(
    walletId: string,
    holdingId: string,
    incomeId: string,
    values: IncomeValues,
  ): Promise<void> {
    return apiClient
      .put(`${holdingIncomeUrl(walletId, holdingId)}/${incomeId}`, values, REFUSAL_SHOWN_IN_FORM)
      .then(() => undefined)
  },

  remove(walletId: string, holdingId: string, incomeId: string): Promise<void> {
    return apiClient
      .delete(`${holdingIncomeUrl(walletId, holdingId)}/${incomeId}`)
      .then(() => undefined)
  },
}
