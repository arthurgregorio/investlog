import { apiClient } from './client'
import type { CashReconciliation } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'

export interface CashTransferPayload {
  destinationWalletId: string
  transferDate: string
  amount: number
  rate?: number
}

export interface CashWithdrawalPayload {
  withdrawalDate: string
  amount: number
  bankName?: string
}

const FAILURE_SHOWN_IN_FORM = { inlineErrorStatuses: 'any' } as const

export const cashApi = {
  transfer(walletId: string, payload: CashTransferPayload): Promise<void> {
    return apiClient
      .post(`/wallets/${walletId}/cash-transfers`, payload, FAILURE_SHOWN_IN_FORM)
      .then(() => undefined)
  },

  deleteTransfer(walletId: string, transferId: string): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/cash-transfers/${transferId}`)
      .then(() => undefined)
  },

  withdrawToBank(walletId: string, payload: CashWithdrawalPayload): Promise<void> {
    return apiClient
      .post(`/wallets/${walletId}/cash-withdrawals`, payload, FAILURE_SHOWN_IN_FORM)
      .then(() => undefined)
  },

  deleteBankWithdrawal(walletId: string, withdrawalId: string): Promise<void> {
    return apiClient
      .delete(`/wallets/${walletId}/cash-withdrawals/${withdrawalId}`)
      .then(() => undefined)
  },

  findReconciliation(): Promise<CashReconciliation[]> {
    return apiClient
      .get<CashReconciliation[]>('/cash-reconciliation', FAILURE_SHOWN_ON_SCREEN)
      .then((r) => r.data)
  },

  markReconciled(walletId: string): Promise<void> {
    return apiClient
      .post(`/wallets/${walletId}/cash-reconciliation`, undefined, FAILURE_SHOWN_IN_FORM)
      .then(() => undefined)
  },
}
