import { fmt } from '@/composables/useFormat'

export interface Maturity {
  maturityDate: string | null
  daysToMaturity: number | null
}

export const NEAR_MATURITY_DAYS = 30
export const MATURITY_YEARS_RANGE = [-10, 40]

const UNDATED_SORT_KEY = '9999-12-31'

export function maturityDateText({ maturityDate, daysToMaturity }: Maturity): string | null {
  if (!maturityDate) return null
  const verb = daysToMaturity != null && daysToMaturity < 0 ? 'Vencido' : 'Vence'
  return `${verb} em ${fmt.date(maturityDate)}`
}

export function maturityText(maturity: Maturity): string | null {
  const { daysToMaturity } = maturity
  const dateText = maturityDateText(maturity)
  if (dateText === null || daysToMaturity == null) return dateText
  if (daysToMaturity === 0) return 'Vence hoje'
  if (daysToMaturity < 0 || daysToMaturity > NEAR_MATURITY_DAYS) return dateText
  return `${dateText} · ${daysToMaturity} ${daysToMaturity === 1 ? 'dia' : 'dias'}`
}

export function maturityToneClass({ maturityDate, daysToMaturity }: Maturity): string {
  if (!maturityDate || daysToMaturity == null || daysToMaturity > NEAR_MATURITY_DAYS) return ''
  const color = daysToMaturity < 0 ? 'has-text-danger-on-scheme' : 'has-text-warning-on-scheme'
  return `${color} has-text-weight-semibold`
}

export function nameWithMaturity(name: string, maturity: Maturity): string {
  const dateText = maturityDateText(maturity)
  return dateText === null ? name : `${name} · ${dateText.toLowerCase()}`
}

export function compareMaturityDates(first: Maturity, second: Maturity): number {
  return (first.maturityDate ?? UNDATED_SORT_KEY).localeCompare(
    second.maturityDate ?? UNDATED_SORT_KEY,
  )
}
