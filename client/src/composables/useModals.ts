import { inject, type InjectionKey } from 'vue'
import type { WalletKind } from '@/types'

export interface ModalControls {
  openAddInvestment: (kind?: WalletKind, walletId?: string) => void
  openCreateWallet: (type?: WalletKind) => void
  openPasswordChange: () => void
  openTrustedDevices: () => void
}

export const ModalKey: InjectionKey<ModalControls> = Symbol('investlog.modals')

export function useModals(): ModalControls {
  const controls = inject(ModalKey)
  if (!controls) throw new Error('useModals() must be used within the App modal provider')
  return controls
}
