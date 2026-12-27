import { apiClient } from './client'
import type { WalletDetail } from '@/types'
import { FAILURE_SHOWN_ON_SCREEN } from './errorDisplay'

export const walletDetailApi = {
  get(walletId: string): Promise<WalletDetail> {
    return apiClient
      .get<WalletDetail>(`/wallets/${walletId}/detail`, FAILURE_SHOWN_ON_SCREEN)
      .then((r) => r.data)
  },
}
