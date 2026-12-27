import { defineStore } from 'pinia'
import { walletsApi } from '@/api/wallets'
import { useLazyResource } from '@/composables/useLazyResource'
import type { WalletResponse } from '@/types'

export const useWalletsStore = defineStore('wallets', () => {
  const {
    data: wallets,
    loaded,
    loading,
    error,
    load,
    revalidate,
    refresh,
    invalidate,
    reset,
  } = useLazyResource<WalletResponse[]>(
    async () => (await walletsApi.findAll()).content,
    () => [],
  )

  function walletById(id: string): WalletResponse | undefined {
    return wallets.value.find((wallet) => wallet.id === id)
  }

  return {
    wallets,
    loaded,
    loading,
    error,
    load,
    revalidate,
    refresh,
    invalidate,
    walletById,
    reset,
  }
})
