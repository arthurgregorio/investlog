import type { IncomeType } from '@/types'

export const INCOME_TYPE_LABELS: Record<IncomeType, string> = {
  DIVIDEND: 'Dividendo',
  INTEREST_ON_EQUITY: 'JCP',
  DISTRIBUTION: 'Rendimento',
}

export const INCOME_TYPES = Object.keys(INCOME_TYPE_LABELS) as IncomeType[]
