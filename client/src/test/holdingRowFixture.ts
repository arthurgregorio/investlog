import type { HoldingRow } from '@/types'

export function holdingRow(overrides: Partial<HoldingRow> = {}): HoldingRow {
  return {
    id: 'holding-1',
    maturityDate: null,
    daysToMaturity: null,
    kind: 'STOCKS',
    name: 'Petrobras',
    ticker: 'PETR4',
    typeLabel: 'Ação ON',
    segmentLabel: null,
    walletId: 'wallet-1',
    walletName: 'Wallet',
    walletCurrency: 'BRL',
    quantity: 10,
    costBasis: 100,
    currentPrice: 10,
    currentValue: 100,
    gain: 0,
    gainPct: 0,
    frozen: false,
    ...overrides,
  }
}
