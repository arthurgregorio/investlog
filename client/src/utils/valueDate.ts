import { fmt } from '@/composables/useFormat'

export const STALE_VALUE_DAYS = 30

export interface ValueDate {
  currentValue: number | null
  valueUpdatedOn?: string | null
  daysSinceValueUpdate?: number | null
}

export interface ValueDateNote {
  date: string
  text: string
  tooltip: string
  icon: string
  toneClass: string
}

function ageText(days: number): string {
  if (days === 0) return 'hoje'
  return `há ${days} ${days === 1 ? 'dia' : 'dias'}`
}

export function valueDateNote({
  currentValue,
  valueUpdatedOn,
  daysSinceValueUpdate,
}: ValueDate): ValueDateNote | null {
  if (currentValue == null || !valueUpdatedOn || daysSinceValueUpdate == null) return null
  const stale = daysSinceValueUpdate > STALE_VALUE_DAYS
  const date = fmt.date(valueUpdatedOn)
  const age = ageText(daysSinceValueUpdate)
  return {
    date,
    text: `Valor atualizado em ${date} · ${age}`,
    tooltip: `Valor atualizado pela última vez em ${date}, ${age}`,
    icon: stale ? 'clock-alert-outline' : 'clock-outline',
    toneClass: stale
      ? 'has-text-warning-on-scheme has-text-weight-semibold'
      : 'has-text-muted has-text-weight-normal',
  }
}
