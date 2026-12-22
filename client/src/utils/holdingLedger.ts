import type { HoldingLedgerEntry, IncomeType, LedgerEntryType } from '@/types'

export const LEDGER_PAGE_SIZE = 10

export interface LedgerRow {
  type: LedgerEntryType
  id: string
  date: string
  quantity: number | null
  unitPrice: number | null
  costs: number | null
  amount: number
  profit: number | null
  incomeType: IncomeType | null
  grossAmount: number | null
  tax: number | null
}

export function toLedgerRow(entry: HoldingLedgerEntry): LedgerRow {
  const isExit = entry.type === 'WITHDRAWAL' || entry.type === 'REINVESTMENT'
  return {
    type: entry.type,
    id: entry.id,
    date: entry.date,
    quantity: entry.quantity != null && isExit ? -entry.quantity : entry.quantity,
    unitPrice: entry.unitPrice,
    costs: isExit ? (entry.fees ?? 0) + (entry.taxes ?? 0) : null,
    amount: entry.netAmount,
    profit: entry.profit,
    incomeType: entry.incomeType,
    grossAmount: entry.grossAmount,
    tax: entry.type === 'INCOME' ? entry.taxes : null,
  }
}
