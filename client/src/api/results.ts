import { apiClient } from './client'
import type { PagedResponse, ResultRow, ResultSummary, ResultType } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'

interface HoldingWithdrawalPayload {
  resultDate: string
  quantity: number
  unitPrice: number
  fees: number
  taxes: number
}

interface FundWithdrawalPayload {
  resultDate: string
  amount: number
  fees: number
  taxes: number
}

const FAILURE_SHOWN_IN_FORM = { inlineErrorStatuses: 'any' } as const

export const resultsApi = {
  findAll(
    params: { page?: number; size?: number; resultType?: ResultType } = {},
  ): Promise<PagedResponse<ResultRow>> {
    return apiClient
      .get<PagedResponse<ResultRow>>('/results', { params, ...FAILURE_SHOWN_ON_SCREEN })
      .then((response) => response.data)
  },

  getSummary(): Promise<ResultSummary> {
    return apiClient
      .get<ResultSummary>('/results/summary', FAILURE_SHOWN_ON_SCREEN)
      .then((response) => response.data)
  },

  withdrawFromStockHolding(
    walletId: string,
    holdingId: string,
    payload: HoldingWithdrawalPayload,
  ): Promise<void> {
    return apiClient
      .post(
        `/wallets/${walletId}/stock-holdings/${holdingId}/withdrawals`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then(() => undefined)
  },

  withdrawFromCryptoHolding(
    walletId: string,
    holdingId: string,
    payload: HoldingWithdrawalPayload,
  ): Promise<void> {
    return apiClient
      .post(
        `/wallets/${walletId}/crypto-holdings/${holdingId}/withdrawals`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then(() => undefined)
  },

  withdrawFromFundHolding(
    walletId: string,
    holdingId: string,
    payload: FundWithdrawalPayload,
  ): Promise<void> {
    return apiClient
      .post(
        `/wallets/${walletId}/fund-holdings/${holdingId}/withdrawals`,
        payload,
        FAILURE_SHOWN_IN_FORM,
      )
      .then(() => undefined)
  },

  deleteStockWithdrawal(walletId: string, holdingId: string, resultId: string): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/stock-holdings/${holdingId}/withdrawals/${resultId}`)
      .then(() => undefined)
  },

  deleteCryptoWithdrawal(walletId: string, holdingId: string, resultId: string): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/crypto-holdings/${holdingId}/withdrawals/${resultId}`)
      .then(() => undefined)
  },

  deleteFundWithdrawal(walletId: string, holdingId: string, resultId: string): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/fund-holdings/${holdingId}/withdrawals/${resultId}`)
      .then(() => undefined)
  },
}
