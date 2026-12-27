import { fmt } from '@/composables/useFormat'
import type { Goal, GoalType } from '@/types'

export const GOAL_TYPES: { value: GoalType; label: string }[] = [
  { value: 'NET_WORTH', label: 'Patrimônio' },
  { value: 'MONTHLY_INCOME', label: 'Renda mensal' },
  { value: 'EMERGENCY_RESERVE', label: 'Reserva' },
]

const SUBTITLES: Record<GoalType, string> = {
  NET_WORTH: 'quanto você quer juntar, em dinheiro de hoje.',
  MONTHLY_INCOME: 'quanto você quer receber por mês, em dinheiro de hoje.',
  EMERGENCY_RESERVE: 'quantos meses do seu custo de vida ela cobre.',
}

export function goalSubtitle(type: GoalType, strategyName: string): string {
  return `${strategyName} · ${SUBTITLES[type]}`
}

export function monthsLabel(months: number): string {
  return `${fmt.quantity(months)} ${months === 1 ? 'mês' : 'meses'}`
}

export function missingMonthsLabel(months: number): string {
  return months > 0 ? monthsLabel(months) : 'menos de 0,1 mês'
}

export function goalTitle(goal: Goal): string {
  if (goal.type === 'NET_WORTH') return `Patrimônio de ${fmt.moneyTrimmed(goal.targetAmount ?? 0)}`
  if (goal.type === 'MONTHLY_INCOME') {
    return `Renda de ${fmt.moneyTrimmed(goal.monthlyIncome ?? 0)} por mês`
  }
  return `Reserva de ${monthsLabel(goal.coverageMonths ?? 0)}`
}
