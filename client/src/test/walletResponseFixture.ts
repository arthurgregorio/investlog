import type { WalletResponse } from '@/types'

export function walletResponse(overrides: Partial<WalletResponse> = {}): WalletResponse {
  return {
    id: 'wallet-1',
    name: 'Wallet',
    kind: 'STOCKS',
    currency: 'BRL',
    holdingCount: 0,
    totalInvested: 0,
    currentValue: null,
    gain: null,
    gainPct: null,
    cash: 0,
    cashReconciled: true,
    createdAt: '2026-01-01T00:00:00Z',
    ...overrides,
  }
}
