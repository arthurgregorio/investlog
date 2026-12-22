import type { IncomeHolding, IncomeValues } from '@/types'

export interface IncomeDraft {
  key: number
  holding: IncomeHolding
  values: IncomeValues
  error?: string
}
