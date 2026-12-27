import type { MdiIconName } from '@/components/ui/mdiIcons'
import { fmt } from '@/composables/useFormat'
import { GOAL_TYPES, missingMonthsLabel, monthsLabel } from '@/utils/goalLabels'
import type { GoalListEntry, GoalStatus, GoalType } from '@/types'

export interface GoalOutlook {
  label: string | null
  value: string
  tag: { label: string; type: 'is-success' | 'is-warning' } | null
}

const WARNING_STATUSES: GoalStatus[] = ['BEHIND', 'UNREACHABLE', 'MISSING']

const ICONS: Record<GoalType, MdiIconName> = {
  NET_WORTH: 'flag-checkered',
  MONTHLY_INCOME: 'cash-multiple',
  EMERGENCY_RESERVE: 'shield-check-outline',
}

const OUTLOOK_TAGS: Partial<Record<GoalStatus, GoalOutlook['tag']>> = {
  AHEAD: { label: 'No ritmo', type: 'is-success' },
  ON_TRACK: { label: 'No ritmo', type: 'is-success' },
  BEHIND: { label: 'Abaixo do planejado', type: 'is-warning' },
  UNREACHABLE: { label: 'Fora de alcance', type: 'is-warning' },
}

const compact = (value: number) => fmt.money(value, 'BRL', { compact: true })

export function goalTypeLabel(type: GoalType): string {
  return GOAL_TYPES.find((goalType) => goalType.value === type)!.label
}

export function goalIcon(type: GoalType): MdiIconName {
  return ICONS[type]
}

export function goalBarClass(status: GoalStatus): string {
  return WARNING_STATUSES.includes(status) ? 'is-warning' : 'is-primary'
}

export function goalBarValue(percentage: number): number {
  return Math.min(percentage, 100)
}

export function goalRowSubtitle(entry: GoalListEntry): string {
  const label = goalTypeLabel(entry.type)
  return entry.type === 'MONTHLY_INCOME'
    ? `${label} de ${compact(entry.monthlyIncome ?? 0)}`
    : label
}

export function goalRowCaption(entry: GoalListEntry): string {
  if (entry.type === 'EMERGENCY_RESERVE') {
    return `${fmt.qty(entry.coveredMonths ?? 0)} de ${monthsLabel(entry.coverageMonths ?? 0)}`
  }
  if (entry.type === 'MONTHLY_INCOME') {
    return `patrimônio necessário: ${compact(entry.currentValue)} de ${compact(entry.requiredAmount ?? 0)}`
  }
  return `${compact(entry.currentValue)} de ${compact(entry.targetAmount ?? 0)}`
}

export function goalOutlook(entry: GoalListEntry): GoalOutlook {
  if (entry.type === 'EMERGENCY_RESERVE') {
    return entry.status === 'MISSING'
      ? { label: 'Falta', value: missingMonthsLabel(entry.missingMonths ?? 0), tag: null }
      : { label: null, value: 'Completa', tag: null }
  }
  if (entry.status === 'REACHED') return { label: 'Previsão', value: 'Alcançado', tag: null }
  return {
    label: 'Previsão',
    value: entry.forecastMonth ? fmt.dateShort(`${entry.forecastMonth}-01`) : 'Sem previsão',
    tag: OUTLOOK_TAGS[entry.status] ?? null,
  }
}
