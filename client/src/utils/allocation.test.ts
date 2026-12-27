import { describe, expect, it } from 'vitest'
import {
  CHART_PALETTE_SIZE,
  chartColor,
  computeAllocation,
  OTHERS_LABEL,
  OTHERS_SHARE_CUTOFF,
  SEGMENTLESS_KEY,
  SEGMENTLESS_LABEL,
  TYPELESS_KEY,
  TYPELESS_LABEL,
  WALLET_KIND_GROUPINGS,
} from './allocation'
import type { HoldingRow } from '@/types'

function rowOf(overrides: Partial<HoldingRow>): HoldingRow {
  return {
    id: 'holding-1',
    maturityDate: null,
    daysToMaturity: null,
    kind: 'STOCKS',
    name: 'Petrobras',
    ticker: 'PETR4',
    typeLabel: 'Ação ON',
    segmentLabel: null,
    walletId: 'wallet-1',
    walletName: 'Wallet',
    walletCurrency: 'BRL',
    quantity: 10,
    costBasis: 100,
    currentPrice: 10,
    currentValue: 100,
    gain: 0,
    gainPct: 0,
    frozen: false,
    ...overrides,
  }
}

function sumOfShares(entries: { share: number }[]) {
  return entries.reduce((sum, entry) => sum + entry.share, 0)
}

describe('chartColor', () => {
  it('hands out the theme palette variables in order', () => {
    expect(chartColor(0)).toBe('var(--chart-1)')
    expect(chartColor(1)).toBe('var(--chart-2)')
    expect(chartColor(CHART_PALETTE_SIZE - 1)).toBe(`var(--chart-${CHART_PALETTE_SIZE})`)
  })

  it('wraps around once the palette is used up', () => {
    expect(chartColor(CHART_PALETTE_SIZE)).toBe('var(--chart-1)')
    expect(chartColor(CHART_PALETTE_SIZE + 2)).toBe('var(--chart-3)')
  })

  it('gives neighbouring entries different colours', () => {
    const colors = Array.from({ length: CHART_PALETTE_SIZE }, (_, index) => chartColor(index))
    expect(new Set(colors).size).toBe(CHART_PALETTE_SIZE)
  })
})

describe('computeAllocation', () => {
  it('returns shares that sum to 100 and are ordered descending', () => {
    const rows = [
      rowOf({ id: 'a', ticker: 'AAAA3', currentValue: 200 }),
      rowOf({ id: 'b', ticker: 'BBBB3', currentValue: 500 }),
      rowOf({ id: 'c', ticker: 'CCCC3', currentValue: 300 }),
    ]

    const { entries, total } = computeAllocation(rows, 'currentValue')

    expect(entries.map((entry) => entry.label)).toEqual(['BBBB3', 'CCCC3', 'AAAA3'])
    expect(entries.map((entry) => entry.share)).toEqual([50, 30, 20])
    expect(sumOfShares(entries)).toBeCloseTo(100, 9)
    expect(total).toBe(1000)
  })

  it('uses the fund name as the label when the row has no ticker', () => {
    const { entries } = computeAllocation(
      [rowOf({ ticker: null, name: 'Fundo Renda Fixa', currentValue: 10 })],
      'currentValue',
    )

    expect(entries[0].label).toBe('Fundo Renda Fixa')
  })

  it('recomputes from cost basis when the metric changes', () => {
    const rows = [
      rowOf({ id: 'a', ticker: 'AAAA3', costBasis: 900, currentValue: 100 }),
      rowOf({ id: 'b', ticker: 'BBBB3', costBasis: 100, currentValue: 900 }),
    ]

    const current = computeAllocation(rows, 'currentValue').entries
    const invested = computeAllocation(rows, 'costBasis').entries

    expect(current.map((entry) => [entry.label, entry.share])).toEqual([
      ['BBBB3', 90],
      ['AAAA3', 10],
    ])
    expect(invested.map((entry) => [entry.label, entry.share])).toEqual([
      ['AAAA3', 90],
      ['BBBB3', 10],
    ])
  })

  it('excludes rows without a current value from the current value metric and counts them', () => {
    const rows = [
      rowOf({ id: 'a', ticker: 'AAAA3', currentValue: 100 }),
      rowOf({ id: 'b', ticker: 'BBBB3', currentValue: null, costBasis: 900 }),
    ]

    const current = computeAllocation(rows, 'currentValue')
    const invested = computeAllocation(rows, 'costBasis')

    expect(current.entries.map((entry) => entry.label)).toEqual(['AAAA3'])
    expect(current.entries[0].share).toBe(100)
    expect(current.excludedCount).toBe(1)
    expect(invested.entries.map((entry) => entry.label)).toEqual(['BBBB3', 'AAAA3'])
    expect(invested.excludedCount).toBe(0)
  })

  it('groups holdings under the cutoff into a single Outros entry that keeps the total at 100', () => {
    const rows = [
      rowOf({ id: 'big', ticker: 'BIGG3', currentValue: 9000 }),
      rowOf({ id: 'small-1', ticker: 'SML1', currentValue: 100 }),
      rowOf({ id: 'small-2', ticker: 'SML2', currentValue: 100 }),
    ]

    const { entries } = computeAllocation(rows, 'currentValue')

    expect(OTHERS_SHARE_CUTOFF).toBe(3)
    expect(entries.map((entry) => entry.label)).toEqual(['BIGG3', OTHERS_LABEL])
    expect(entries[1].isOthers).toBe(true)
    expect(entries[1].value).toBe(200)
    expect(sumOfShares(entries)).toBeCloseTo(100, 9)
  })

  it('keeps Outros last in the legend even when it outweighs the other entries', () => {
    const smallRows = Array.from({ length: 20 }, (_, index) =>
      rowOf({ id: `small-${index}`, ticker: `SML${index}`, currentValue: 29 }),
    )
    const rows = [
      rowOf({ id: 'big', ticker: 'BIGG3', currentValue: 400 }),
      rowOf({ id: 'mid', ticker: 'MIDD3', currentValue: 300 }),
      ...smallRows,
    ]

    const { entries } = computeAllocation(rows, 'currentValue')

    expect(entries.map((entry) => entry.label)).toEqual(['BIGG3', 'MIDD3', OTHERS_LABEL])
    expect(entries[2].share).toBeGreaterThan(entries[0].share)
    expect(sumOfShares(entries)).toBeCloseTo(100, 9)
  })

  it('collapses a single holding under the cutoff into Outros', () => {
    const rows = [
      rowOf({ id: 'big', ticker: 'BIGG3', currentValue: 9900 }),
      rowOf({ id: 'small', ticker: 'SML1', currentValue: 100 }),
    ]

    const { entries } = computeAllocation(rows, 'currentValue')

    expect(entries.map((entry) => entry.label)).toEqual(['BIGG3', OTHERS_LABEL])
  })

  it('does not collapse anything when every holding is under the cutoff and the palette covers them', () => {
    const rows = Array.from({ length: 10 }, (_, index) =>
      rowOf({ id: `small-${index}`, ticker: `SML${index}`, currentValue: 10 }),
    )

    const { entries } = computeAllocation(rows, 'currentValue', 20)

    expect(entries).toHaveLength(10)
    expect(entries.some((entry) => entry.isOthers)).toBe(false)
  })

  it.each([1, 3])(
    'never draws more palette slices than colours when the cutoff is %s percent',
    (cutoff) => {
      const rows = Array.from({ length: 40 }, (_, index) =>
        rowOf({ id: `small-${index}`, ticker: `SML${index}`, currentValue: 10 }),
      )

      const { entries } = computeAllocation(rows, 'currentValue', cutoff)

      expect(entries).toHaveLength(CHART_PALETTE_SIZE + 1)
      expect(entries[CHART_PALETTE_SIZE].isOthers).toBe(true)
      expect(entries[CHART_PALETTE_SIZE].name).toBe('30 investimentos')
      expect(sumOfShares(entries)).toBeCloseTo(100, 9)
    },
  )

  it('treats a holding exactly at the cutoff as its own entry', () => {
    const rows = [
      rowOf({ id: 'big', ticker: 'BIGG3', currentValue: 9400 }),
      rowOf({ id: 'edge', ticker: 'EDGE3', currentValue: 300 }),
      rowOf({ id: 'small', ticker: 'SML1', currentValue: 150 }),
      rowOf({ id: 'small-2', ticker: 'SML2', currentValue: 150 }),
    ]

    const labels = computeAllocation(rows, 'currentValue').entries.map((entry) => entry.label)

    expect(labels).toContain('EDGE3')
    expect(labels).toContain(OTHERS_LABEL)
  })

  it('returns no entries for an empty wallet or when nothing has a value', () => {
    expect(computeAllocation([], 'currentValue').entries).toEqual([])
    const unpriced = computeAllocation([rowOf({ currentValue: null })], 'currentValue')
    expect(unpriced.entries).toEqual([])
    expect(unpriced.excludedCount).toBe(1)
    expect(unpriced.topThreeShare).toBeNull()
  })

  it('adds the company name beside the ticker, and none for a fund or a repeated name', () => {
    const { entries } = computeAllocation(
      [
        rowOf({ id: 'a', ticker: 'AAAA3', name: 'Empresa A', currentValue: 300 }),
        rowOf({ id: 'b', ticker: null, name: 'Fundo Renda Fixa', currentValue: 200 }),
        rowOf({ id: 'c', ticker: 'CCCC3', name: 'CCCC3', currentValue: 100 }),
      ],
      'currentValue',
    )

    expect(entries.map((entry) => entry.name)).toEqual(['Empresa A', null, null])
    expect(entries.some((entry) => entry.nameIsMaturity)).toBe(false)
  })

  it('puts the maturity text in the name of a dated fund', () => {
    const { entries } = computeAllocation(
      [
        rowOf({
          ticker: null,
          name: 'LCA',
          maturityDate: '2027-01-15',
          daysToMaturity: 25,
          currentValue: 100,
        }),
      ],
      'currentValue',
    )

    expect(entries.map((entry) => entry.name)).toEqual(['Vence em 15/01/2027 · 25 dias'])
    expect(entries[0]!.nameIsMaturity).toBe(true)
  })

  it('names the Outros entry after how many holdings it groups', () => {
    const oneSmall = computeAllocation(
      [
        rowOf({ id: 'big', ticker: 'BIGG3', currentValue: 9900 }),
        rowOf({ id: 'small', ticker: 'SML1', currentValue: 100 }),
      ],
      'currentValue',
    ).entries
    const twoSmall = computeAllocation(
      [
        rowOf({ id: 'big', ticker: 'BIGG3', currentValue: 9800 }),
        rowOf({ id: 'small-1', ticker: 'SML1', currentValue: 100 }),
        rowOf({ id: 'small-2', ticker: 'SML2', currentValue: 100 }),
      ],
      'currentValue',
    ).entries

    expect(oneSmall[1].name).toBe('1 investimento')
    expect(twoSmall[1].name).toBe('2 investimentos')
  })

  it('reports the combined share of the three largest holdings only when there are more than three', () => {
    const threeRows = [
      rowOf({ id: 'a', ticker: 'AAAA3', currentValue: 500 }),
      rowOf({ id: 'b', ticker: 'BBBB3', currentValue: 300 }),
      rowOf({ id: 'c', ticker: 'CCCC3', currentValue: 200 }),
    ]
    const fourRows = [...threeRows, rowOf({ id: 'd', ticker: 'DDDD3', currentValue: 1000 })]

    expect(computeAllocation(threeRows, 'currentValue').topThreeShare).toBeNull()
    expect(computeAllocation(fourRows, 'currentValue').topThreeShare).toBeCloseTo(
      (1800 / 2000) * 100,
      9,
    )
  })

  it('counts the three largest individual holdings, not the grouped Outros entry', () => {
    const rows = [
      rowOf({ id: 'a', ticker: 'AAAA3', currentValue: 4000 }),
      rowOf({ id: 'b', ticker: 'BBBB3', currentValue: 3000 }),
      rowOf({ id: 'c', ticker: 'CCCC3', currentValue: 2000 }),
      rowOf({ id: 'd', ticker: 'DDDD3', currentValue: 900 }),
      rowOf({ id: 'e', ticker: 'EEEE3', currentValue: 50 }),
      rowOf({ id: 'f', ticker: 'FFFF3', currentValue: 50 }),
    ]

    expect(computeAllocation(rows, 'currentValue').topThreeShare).toBeCloseTo(90, 9)
  })
})

describe('computeAllocation by segment', () => {
  function bySegment(rows: HoldingRow[]) {
    return computeAllocation(rows, 'currentValue', OTHERS_SHARE_CUTOFF, 'segment')
  }

  it('sums the holdings of each segment and buckets the unsegmented ones', () => {
    const { entries, total, topThreeShare } = bySegment([
      rowOf({ id: 'a', segmentLabel: 'Energia', currentValue: 300 }),
      rowOf({ id: 'b', segmentLabel: 'Energia', currentValue: 200 }),
      rowOf({ id: 'c', segmentLabel: 'Tecnologia', currentValue: 100 }),
      rowOf({ id: 'd', segmentLabel: 'Bancos', currentValue: 150 }),
      rowOf({ id: 'e', segmentLabel: null, currentValue: 250 }),
    ])

    expect(total).toBe(1000)
    expect(entries.map((entry) => [entry.label, entry.value, entry.name])).toEqual([
      ['Energia', 500, '2 investimentos'],
      [SEGMENTLESS_LABEL, 250, '1 investimento'],
      ['Bancos', 150, '1 investimento'],
      ['Tecnologia', 100, '1 investimento'],
    ])
    expect(entries[1].key).toBe(SEGMENTLESS_KEY)
    expect(sumOfShares(entries)).toBeCloseTo(100, 9)
    expect(topThreeShare).toBeNull()
  })

  it('keeps a segment named like the bucket apart from the unsegmented holdings', () => {
    const { entries } = bySegment([
      rowOf({ id: 'a', segmentLabel: SEGMENTLESS_KEY, currentValue: 100 }),
      rowOf({ id: 'b', segmentLabel: null, currentValue: 100 }),
    ])

    expect(entries).toHaveLength(2)
  })

  it('folds the small segments into Outros counted in segments', () => {
    const { entries } = bySegment([
      rowOf({ id: 'a', segmentLabel: 'Energia', currentValue: 960 }),
      rowOf({ id: 'b', segmentLabel: 'Saúde', currentValue: 20 }),
      rowOf({ id: 'c', segmentLabel: 'Varejo', currentValue: 20 }),
    ])

    expect(entries.map((entry) => entry.label)).toEqual(['Energia', OTHERS_LABEL])
    expect(entries[1].name).toBe('2 segmentos')
  })

  it('names a single folded segment in the singular', () => {
    const { entries } = bySegment([
      rowOf({ id: 'a', segmentLabel: 'Energia', currentValue: 980 }),
      rowOf({ id: 'b', segmentLabel: 'Saúde', currentValue: 20 }),
    ])

    expect(entries[1].name).toBe('1 segmento')
  })
})

describe('computeAllocation by type', () => {
  function byType(rows: HoldingRow[]) {
    return computeAllocation(rows, 'currentValue', OTHERS_SHARE_CUTOFF, 'type')
  }

  it('sums the holdings of each type and buckets the typeless ones', () => {
    const { entries, total, topThreeShare } = byType([
      rowOf({ id: 'a', typeLabel: 'Ação', currentValue: 300 }),
      rowOf({ id: 'b', typeLabel: 'Ação', currentValue: 200 }),
      rowOf({ id: 'c', typeLabel: 'ETF', currentValue: 100 }),
      rowOf({ id: 'd', typeLabel: 'FII', currentValue: 150 }),
      rowOf({ id: 'e', typeLabel: null, currentValue: 250 }),
    ])

    expect(total).toBe(1000)
    expect(entries.map((entry) => [entry.label, entry.value, entry.name])).toEqual([
      ['Ação', 500, '2 investimentos'],
      [TYPELESS_LABEL, 250, '1 investimento'],
      ['FII', 150, '1 investimento'],
      ['ETF', 100, '1 investimento'],
    ])
    expect(entries[0].key).toBe('type:Ação')
    expect(entries[1].key).toBe(TYPELESS_KEY)
    expect(sumOfShares(entries)).toBeCloseTo(100, 9)
    expect(topThreeShare).toBeNull()
  })

  it('ignores the segment when grouping by type', () => {
    const { entries } = byType([
      rowOf({ id: 'a', typeLabel: 'Ação', segmentLabel: 'Energia', currentValue: 100 }),
      rowOf({ id: 'b', typeLabel: 'Ação', segmentLabel: 'Bancos', currentValue: 100 }),
    ])

    expect(entries.map((entry) => entry.label)).toEqual(['Ação'])
  })

  it('keeps a type named like the bucket apart from the typeless holdings', () => {
    const { entries } = byType([
      rowOf({ id: 'a', typeLabel: TYPELESS_KEY, currentValue: 100 }),
      rowOf({ id: 'b', typeLabel: null, currentValue: 100 }),
    ])

    expect(entries).toHaveLength(2)
  })

  it('folds the small types into Outros counted in types', () => {
    const { entries } = byType([
      rowOf({ id: 'a', typeLabel: 'Ação', currentValue: 960 }),
      rowOf({ id: 'b', typeLabel: 'BDR', currentValue: 20 }),
      rowOf({ id: 'c', typeLabel: 'ETF', currentValue: 20 }),
    ])

    expect(entries.map((entry) => entry.label)).toEqual(['Ação', OTHERS_LABEL])
    expect(entries[1].name).toBe('2 tipos')
  })

  it('names a single folded type in the singular', () => {
    const { entries } = byType([
      rowOf({ id: 'a', typeLabel: 'Ação', currentValue: 980 }),
      rowOf({ id: 'b', typeLabel: 'BDR', currentValue: 20 }),
    ])

    expect(entries[1].name).toBe('1 tipo')
  })
})

describe('WALLET_KIND_GROUPINGS', () => {
  it('offers holding, type and segment to every kind', () => {
    expect(WALLET_KIND_GROUPINGS).toEqual({
      STOCKS: ['holding', 'type', 'segment'],
      FUNDS: ['holding', 'type', 'segment'],
      CRYPTO: ['holding', 'type', 'segment'],
    })
  })
})
