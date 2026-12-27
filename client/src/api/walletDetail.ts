import { apiClient } from './client'
import type { WalletDetail } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'

const UNKNOWN_WALLET_STATUSES = [400, 404]

export const walletDetailApi = {
  get(walletId: string): Promise<WalletDetail | null> {
    return apiClient
      .get<WalletDetail>(`/wallets/${walletId}/detail`, {
        ...FAILURE_SHOWN_ON_SCREEN,
        validateStatus: (status) => status === 200 || UNKNOWN_WALLET_STATUSES.includes(status),
      })
      .then((response) => (response.status === 200 ? response.data : null))
  },
}
