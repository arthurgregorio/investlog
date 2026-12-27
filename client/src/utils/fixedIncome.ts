import { fmt } from '@/composables/useFormat'
import { NEAR_MATURITY_DAYS } from '@/utils/maturity'
import type { FixedIncomeFund } from '@/types'

export interface MaturityGroup {
  key: string
  title: string
  overdue: boolean
  funds: FixedIncomeFund[]
  amount: number
}

export interface MaturityYear {
  year: string
  amount: number
  fundCount: number
}

export function countText(count: number, singular: string, plural: string): string {
  return `${count} ${count === 1 ? singular : plural}`
}

export function shareText(percentage: number): string {
  return `${percentage.toFixed(1).replace('.', ',')}%`
}

export function limitText(limitPercentage: number): string {
  return `${limitPercentage.toLocaleString('pt-BR')}%`
}

function totalOf(funds: FixedIncomeFund[]): number {
  return funds.reduce((total, fund) => total + fund.currentValue, 0)
}

function isOverdue(fund: FixedIncomeFund): boolean {
  return fund.daysToMaturity != null && fund.daysToMaturity < 0
}

function upcomingByYear(funds: FixedIncomeFund[]): [string, FixedIncomeFund[]][] {
  const years = new Map<string, FixedIncomeFund[]>()
  for (const fund of funds) {
    if (!fund.maturityDate || isOverdue(fund)) continue
    const year = fund.maturityDate.slice(0, 4)
    years.set(year, [...(years.get(year) ?? []), fund])
  }
  return [...years.entries()].sort(([first], [second]) => first.localeCompare(second))
}

export function maturityYears(funds: FixedIncomeFund[]): MaturityYear[] {
  return upcomingByYear(funds).map(([year, yearFunds]) => ({
    year,
    amount: totalOf(yearFunds),
    fundCount: yearFunds.length,
  }))
}

export function maturityGroups(funds: FixedIncomeFund[], currency: string): MaturityGroup[] {
  const group = (
    key: string,
    name: string,
    groupFunds: FixedIncomeFund[],
    overdue = false,
  ): MaturityGroup => {
    const amount = totalOf(groupFunds)
    return {
      key,
      title: `${name} · ${fmt.money(amount, currency)}`,
      overdue,
      funds: groupFunds,
      amount,
    }
  }

  return [
    group('overdue', 'Vencidos', funds.filter(isOverdue), true),
    ...upcomingByYear(funds).map(([year, yearFunds]) => group(year, year, yearFunds)),
    group(
      'undated',
      'Sem vencimento',
      funds.filter((fund) => !fund.maturityDate),
    ),
  ].filter((candidate) => candidate.funds.length > 0)
}

export function maturityCellText({ maturityDate, daysToMaturity }: FixedIncomeFund): string {
  if (!maturityDate) return '—'
  const date = fmt.date(maturityDate)
  if (daysToMaturity == null || daysToMaturity < 0 || daysToMaturity > NEAR_MATURITY_DAYS) {
    return date
  }
  if (daysToMaturity === 0) return `${date} · hoje`
  return `${date} · ${countText(daysToMaturity, 'dia', 'dias')}`
}
