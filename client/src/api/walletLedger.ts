import { apiClient } from './client'
import type { PagedResponse, WalletLedgerEntry } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'

export const walletLedgerApi = {
  findAll(
    walletId: string,
    params: { page?: number; size?: number } = {},
  ): Promise<PagedResponse<WalletLedgerEntry>> {
    return apiClient
      .get<PagedResponse<WalletLedgerEntry>>(`/wallets/${walletId}/ledger`, {
        params,
        ...FAILURE_SHOWN_ON_SCREEN,
      })
      .then((response) => response.data)
  },
}
