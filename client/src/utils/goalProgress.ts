import { fmt } from '@/composables/useFormat'
import { missingMonthsLabel, monthsLabel } from '@/utils/goalLabels'
import type { Goal, GoalDetail } from '@/types'

interface GoalTag {
  label: string
  type: 'is-success' | 'is-warning' | 'is-info'
}

interface GoalCard {
  key: string
  label: string
  value: string
  valueClass?: string
  foot: string
}

const compact = (value: number) => fmt.money(value, 'BRL', { compact: true })

const monthLabel = (yearMonth: string) => fmt.dateShort(`${yearMonth}-01`)

const percentage = (value: number) => `${fmt.quantity(Math.round(value * 100) / 100)}%`

function monthNumber(yearMonth: string): number {
  const [year, month] = yearMonth.split('-').map(Number)
  return year * 12 + month
}

export function targetAmountOf(detail: GoalDetail): number {
  return detail.requiredAmount ?? detail.goal.targetAmount ?? 0
}

export function goalTag(detail: GoalDetail): GoalTag | null {
  const reserve = detail.goal.type === 'EMERGENCY_RESERVE'
  const difference = Math.abs(detail.currentValue - (detail.plannedToday ?? 0))
  switch (detail.status) {
    case 'REACHED':
      return {
        label: reserve ? 'Reserva completa' : 'Objetivo alcançado',
        type: 'is-success',
      }
    case 'AHEAD':
      return { label: `${compact(difference)} acima do planejado`, type: 'is-success' }
    case 'BEHIND':
      return { label: `${compact(difference)} abaixo do planejado`, type: 'is-warning' }
    case 'ON_TRACK':
      return { label: 'No ritmo', type: 'is-success' }
    case 'UNREACHABLE':
      return { label: 'Fora de alcance', type: 'is-warning' }
    case 'MISSING': {
      const months = detail.missingMonths ?? 0
      return {
        label: `${months === 1 || months === 0 ? 'Falta' : 'Faltam'} ${missingMonthsLabel(months)}`,
        type: 'is-info',
      }
    }
    default:
      return null
  }
}

export function goalCaption(goal: Goal, requiredAmount: number | null): string {
  if (goal.type === 'EMERGENCY_RESERVE') {
    return `Custo de vida de ${fmt.moneyTrimmed(goal.monthlyCost ?? 0)} por mês`
  }
  const parts = [
    `${fmt.moneyTrimmed(goal.monthlyContribution ?? 0)} por mês`,
    `${percentage(goal.realReturn ?? 0)} a.a. acima da inflação`,
    `desde ${fmt.dateShort(goal.anchorDate ?? goal.startDate!)}`,
  ]
  if (goal.type === 'MONTHLY_INCOME') {
    parts.unshift(
      `Precisa de ${fmt.moneyTrimmed(requiredAmount ?? 0)} a ${percentage(goal.incomeYield ?? 0)} a.a.`,
    )
  }
  return parts.join(' · ')
}

function forecastFoot(detail: GoalDetail): string {
  if (detail.status === 'NONE' || !detail.plannedMonth) return 'com o aporte e a taxa planejados'
  const months = monthNumber(detail.plannedMonth) - monthNumber(detail.forecastMonth!)
  if (months === 0) return 'no prazo planejado'
  const direction = months > 0 ? 'antes' : 'depois'
  return `${monthsLabel(Math.abs(months))} ${direction} do planejado (${monthLabel(detail.plannedMonth)})`
}

function forecastCard(detail: GoalDetail): GoalCard {
  const card = { key: 'forecast', label: 'Previsão de chegada' }
  if (detail.status === 'REACHED') {
    return { ...card, value: 'Alcançado', foot: 'objetivo atingido' }
  }
  if (!detail.forecastMonth) {
    return {
      ...card,
      value: 'Sem previsão',
      foot: 'Com o aporte e a taxa planejados, não chega lá',
    }
  }
  return { ...card, value: monthLabel(detail.forecastMonth), foot: forecastFoot(detail) }
}

function missingReturnReason(detail: GoalDetail): string {
  if (!detail.ipca.lastMonth) {
    return detail.ipca.syncEnabled ? 'Aguardando a série do IPCA' : 'Sem a série do IPCA'
  }
  return 'Disponível após o primeiro registro'
}

function returnCard(detail: GoalDetail): GoalCard {
  const card = { key: 'return', label: 'Rentabilidade real' }
  if (detail.realReturn === null) {
    return { ...card, value: '—', foot: missingReturnReason(detail) }
  }
  const nominal =
    detail.goal.type === 'MONTHLY_INCOME'
      ? []
      : [`nominal ${fmt.percentageSigned(detail.nominalReturn ?? 0)}`]
  return {
    ...card,
    value: fmt.percentageSigned(detail.realReturn),
    valueClass: detail.realReturn >= 0 ? 'gl-up' : 'gl-down',
    foot: [
      ...nominal,
      `IPCA ${(detail.inflation ?? 0) < 0 ? '−' : ''}${fmt.percentage(detail.inflation ?? 0)}`,
      `desde ${fmt.dateShort(detail.returnSince!)}`,
    ].join(' · '),
  }
}

export function goalCards(detail: GoalDetail): GoalCard[] {
  const goal = detail.goal
  if (goal.type === 'EMERGENCY_RESERVE') {
    return [
      {
        key: 'months',
        label: 'Meses cobertos',
        value: `${fmt.quantity(detail.coveredMonths ?? 0)} de ${fmt.quantity(goal.coverageMonths ?? 0)}`,
        foot: [
          `${compact(detail.currentValue)} guardados`,
          `${compact(goal.monthlyCost ?? 0)} por mês`,
          ...(detail.status === 'MISSING' && detail.missingMonths === 0
            ? ['falta menos de 0,1 mês']
            : []),
        ].join(' · '),
      },
      {
        key: 'missing',
        label: 'Falta juntar',
        value: compact(detail.missingAmount ?? 0),
        foot: `para chegar a ${compact(targetAmountOf(detail))}`,
      },
      returnCard(detail),
    ]
  }

  const progress = {
    key: 'progress',
    label: 'Progresso',
    value: `${detail.percentage}%`,
    foot: `${compact(detail.currentValue)} de ${compact(targetAmountOf(detail))}`,
  }
  const income = {
    key: 'income',
    label: 'Renda recebida por mês',
    value: fmt.money(detail.averageMonthlyIncome ?? 0),
    foot: `média de 12 meses · objetivo ${compact(goal.monthlyIncome ?? 0)}`,
  }
  return [
    progress,
    ...(goal.type === 'MONTHLY_INCOME' ? [income] : []),
    forecastCard(detail),
    returnCard(detail),
  ]
}
