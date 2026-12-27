import { fmt } from '@/composables/useFormat'
import { monthsLabel } from '@/utils/goalLabels'
import { targetAmountOf } from '@/utils/goalProgress'
import { fromDayNumber, fromIsoDate, toDayNumber, toIsoDate } from '@/utils/isoDate'
import type { GoalDetail, GoalPoint } from '@/types'

export type GoalValueMode = 'real' | 'nominal'
export type GoalRange = 'recent' | 'target'

export interface ChartPoint {
  x: number
  y: number
}

export interface GoalChartData {
  actual: ChartPoint[]
  planned: ChartPoint[]
  projection: ChartPoint[]
  target: { value: number; label: string }
  marker: { x: number; label: string } | null
  from: number
  to: number
}

const RECENT_MONTHS = 12
const MINIMUM_MONTHS = 3
const LITTLE_HISTORY_DAYS = 92

function shiftMonths(iso: string, months: number): string {
  const date = fromIsoDate(iso)
  const day = date.getDate()
  date.setDate(1)
  date.setMonth(date.getMonth() + months)
  const lastDay = new Date(date.getFullYear(), date.getMonth() + 1, 0).getDate()
  date.setDate(Math.min(day, lastDay))
  return toIsoDate(date)
}

function points(series: GoalPoint[], mode: GoalValueMode): ChartPoint[] {
  return series.flatMap((point) => {
    const value = mode === 'real' ? (point.real ?? point.nominal) : point.nominal
    return value === null ? [] : [{ x: toDayNumber(point.date), y: value }]
  })
}

function lastDate(series: GoalPoint[]): string | undefined {
  return series[series.length - 1]?.date
}

function todayOf(detail: GoalDetail): string {
  return detail.projection[0]?.date ?? lastDate(detail.actual) ?? toIsoDate(new Date())
}

function rawRangeOf(detail: GoalDetail, mode: GoalValueMode, range: GoalRange) {
  const today = todayOf(detail)
  const reserve = detail.goal.type === 'EMERGENCY_RESERVE'
  const history = detail.actual[0]?.date
  const lastPoint = [detail.planned, detail.projection, detail.actual]
    .map((series) => lastDate(series) ?? today)
    .reduce((latest, date) => (date > latest ? date : latest))

  if (reserve) return { from: history ?? today, to: today }
  if (range === 'target') {
    const from = detail.goal.anchorDate ?? history ?? today
    return { from, to: mode === 'nominal' ? today : lastPoint }
  }

  const earliest = shiftMonths(today, -RECENT_MONTHS)
  const latest = shiftMonths(today, -MINIMUM_MONTHS)
  const start = history ?? today
  const from = start < earliest ? earliest : start > latest ? latest : start
  const ahead = Math.round(toDayNumber(today) - toDayNumber(from))
  return {
    from,
    to: mode === 'nominal' ? today : fromDayNumber(toDayNumber(today) + ahead),
  }
}

function rangeOf(detail: GoalDetail, mode: GoalValueMode, range: GoalRange) {
  const { from, to } = rawRangeOf(detail, mode, range)
  const latest = shiftMonths(to, -MINIMUM_MONTHS)
  return { from: from < latest ? from : latest, to }
}

function markerOf(detail: GoalDetail): GoalChartData['marker'] {
  const today = todayOf(detail)
  const first = detail.firstRecordDate
  if (!first) {
    return detail.goal.startDate === today
      ? { x: toDayNumber(today), label: 'objetivo criado hoje' }
      : null
  }
  if (toDayNumber(today) - toDayNumber(first) > LITTLE_HISTORY_DAYS) return null
  return { x: toDayNumber(first), label: `registros desde ${fmt.date(first)}` }
}

export function goalChartData(
  detail: GoalDetail,
  mode: GoalValueMode,
  range: GoalRange,
): GoalChartData {
  const { from, to } = rangeOf(detail, mode, range)
  const today = toDayNumber(todayOf(detail))
  const reserve = detail.goal.type === 'EMERGENCY_RESERVE'
  const planned = points(detail.planned, mode)
  const coverage = detail.goal.coverageMonths ?? 0

  return {
    actual: points(detail.actual, mode),
    planned: mode === 'nominal' ? planned.filter((point) => point.x <= today) : planned,
    projection: mode === 'nominal' ? [] : points(detail.projection, mode),
    target: reserve
      ? { value: coverage, label: `objetivo: ${monthsLabel(coverage)}` }
      : { value: targetAmountOf(detail), label: 'objetivo' },
    marker: markerOf(detail),
    from: toDayNumber(from),
    to: toDayNumber(to),
  }
}

export function goalChartNote(detail: GoalDetail, mode: GoalValueMode): string {
  const lastMonth = detail.ipca.lastMonth
  if (detail.goal.type === 'EMERGENCY_RESERVE') {
    const adjustment = lastMonth ? 'os dois corrigidos pelo IPCA' : 'sem descontar a inflação'
    return `Meses cobertos = valor da estratégia dividido pelo custo de vida, ${adjustment}.`
  }
  if (!lastMonth) return 'Valores nominais, sem descontar a inflação.'
  if (mode === 'nominal') {
    return 'Valores como foram registrados. A linha planejada é corrigida pelo IPCA de cada mês e não há projeção, porque a inflação futura é desconhecida.'
  }
  const published = `Valores em reais de ${fmt.dateShort(`${lastMonth}-01`)}, o último mês de IPCA publicado.`
  return detail.projection.length ? `${published} A linha pontilhada é a projeção.` : published
}

export function goalLegend(detail: GoalDetail, mode: GoalValueMode) {
  const entry = (key: string, label: string, color: string, value: number) => ({
    key,
    label,
    color,
    value,
    share: '',
  })
  const inTodayMoney = mode === 'real' && detail.ipca.lastMonth !== null

  return [
    ...(detail.firstRecordDate
      ? [entry('actual', 'Realizado hoje', 'var(--primary)', detail.currentValue)]
      : []),
    ...(detail.plannedToday === null
      ? []
      : [
          entry(
            'planned',
            mode === 'real' ? 'Planejado para hoje' : 'Planejado para hoje, corrigido pelo IPCA',
            'var(--text-muted)',
            detail.plannedToday,
          ),
        ]),
    entry(
      'target',
      inTodayMoney ? 'Objetivo' : 'Objetivo, em dinheiro de hoje',
      'var(--up)',
      targetAmountOf(detail),
    ),
  ]
}
