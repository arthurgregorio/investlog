import { maturityText } from '@/utils/maturity'
import type { HoldingRow, WalletKind } from '@/types'

export type AllocationMetric = 'currentValue' | 'costBasis'

export type AllocationGrouping = 'holding' | 'type' | 'segment'

export const OTHERS_SHARE_CUTOFF = 3
export const OTHERS_LABEL = 'Outros'

export const SEGMENTLESS_KEY = 'segmentless'
export const SEGMENTLESS_LABEL = 'Sem segmento'

export const TYPELESS_KEY = 'typeless'
export const TYPELESS_LABEL = 'Sem tipo'

export const TOP_POSITIONS_COUNT = 3

export const CHART_PALETTE_SIZE = 10
export const OTHERS_COLOR = 'var(--text-muted)'
export const UNCLASSIFIED_COLOR = 'var(--border-strong)'

export const WALLET_KIND_GROUPINGS: Record<WalletKind, AllocationGrouping[]> = {
  STOCKS: ['holding', 'type', 'segment'],
  FUNDS: ['holding', 'type', 'segment'],
  CRYPTO: ['holding', 'type', 'segment'],
}

export interface AllocationEntry {
  key: string
  label: string
  name: string | null
  nameIsMaturity?: boolean
  value: number
  share: number
  isOthers: boolean
}

export interface Allocation {
  entries: AllocationEntry[]
  total: number
  excludedCount: number
  topThreeShare: number | null
}

interface CountedRow {
  row: HoldingRow
  value: number
}

function metricValue(row: HoldingRow, metric: AllocationMetric): number | null {
  return metric === 'currentValue' ? row.currentValue : row.costBasis
}

function investmentCount(count: number): string {
  return count === 1 ? '1 investimento' : `${count} investimentos`
}

interface GroupDimension {
  labelOf: (row: HoldingRow) => string | null
  keyPrefix: string
  emptyKey: string
  emptyLabel: string
  groupCount: (count: number) => string
}

const GROUP_DIMENSIONS: Record<Exclude<AllocationGrouping, 'holding'>, GroupDimension> = {
  type: {
    labelOf: (row) => row.typeLabel,
    keyPrefix: 'type',
    emptyKey: TYPELESS_KEY,
    emptyLabel: TYPELESS_LABEL,
    groupCount: (count) => (count === 1 ? '1 tipo' : `${count} tipos`),
  },
  segment: {
    labelOf: (row) => row.segmentLabel,
    keyPrefix: 'segment',
    emptyKey: SEGMENTLESS_KEY,
    emptyLabel: SEGMENTLESS_LABEL,
    groupCount: (count) => (count === 1 ? '1 segmento' : `${count} segmentos`),
  },
}

function holdingEntries(counted: CountedRow[], total: number): AllocationEntry[] {
  return counted.map(({ row, value }) => {
    const maturity = row.ticker ? null : maturityText(row)
    const companyName = row.ticker && row.name !== row.ticker ? row.name : null
    return {
      key: row.id,
      label: row.ticker ?? row.name,
      name: maturity ?? (companyName || null),
      ...(maturity !== null && { nameIsMaturity: true }),
      value,
      share: (value / total) * 100,
      isOthers: false,
    }
  })
}

function groupedEntries(
  counted: CountedRow[],
  total: number,
  dimension: GroupDimension,
): AllocationEntry[] {
  const groups = new Map<string, { label: string; value: number; count: number }>()
  for (const { row, value } of counted) {
    const label = dimension.labelOf(row)
    const key = label == null ? dimension.emptyKey : `${dimension.keyPrefix}:${label}`
    const group = groups.get(key) ?? {
      label: label ?? dimension.emptyLabel,
      value: 0,
      count: 0,
    }
    group.value += value
    group.count += 1
    groups.set(key, group)
  }
  return [...groups].map(([key, group]) => ({
    key,
    label: group.label,
    name: investmentCount(group.count),
    value: group.value,
    share: (group.value / total) * 100,
    isOthers: false,
  }))
}

export function computeAllocation(
  rows: HoldingRow[],
  metric: AllocationMetric,
  othersShareCutoff: number = OTHERS_SHARE_CUTOFF,
  grouping: AllocationGrouping = 'holding',
): Allocation {
  const excludedCount = rows.filter((row) => metricValue(row, metric) == null).length
  const counted = rows
    .map((row) => ({ row, value: metricValue(row, metric) }))
    .filter((item): item is CountedRow => item.value != null && item.value > 0)

  const total = counted.reduce((sum, item) => sum + item.value, 0)
  if (total === 0) return { entries: [], total: 0, excludedCount, topThreeShare: null }

  const individual =
    grouping === 'holding'
      ? holdingEntries(counted, total)
      : groupedEntries(counted, total, GROUP_DIMENSIONS[grouping])

  const bySizeDescending = (first: AllocationEntry, second: AllocationEntry) =>
    second.share - first.share
  const topThreeShare =
    grouping === 'holding' && individual.length > TOP_POSITIONS_COUNT
      ? [...individual]
          .sort(bySizeDescending)
          .slice(0, TOP_POSITIONS_COUNT)
          .reduce((sum, entry) => sum + entry.share, 0)
      : null
  const sorted = [...individual].sort(bySizeDescending)
  const aboveCutoff = sorted.filter((entry) => entry.share >= othersShareCutoff)
  const kept = (aboveCutoff.length === 0 ? sorted : aboveCutoff).slice(0, CHART_PALETTE_SIZE)
  const small = sorted.slice(kept.length)

  if (small.length === 0) {
    return { entries: kept, total, excludedCount, topThreeShare }
  }

  const others: AllocationEntry = {
    key: 'others',
    label: OTHERS_LABEL,
    name:
      grouping === 'holding'
        ? investmentCount(small.length)
        : GROUP_DIMENSIONS[grouping].groupCount(small.length),
    value: small.reduce((sum, entry) => sum + entry.value, 0),
    share: small.reduce((sum, entry) => sum + entry.share, 0),
    isOthers: true,
  }

  return {
    entries: [...kept, others],
    total,
    excludedCount,
    topThreeShare,
  }
}

export function chartColor(index: number): string {
  return `var(--chart-${(index % CHART_PALETTE_SIZE) + 1})`
}
