import { describe, expect, it } from 'vitest'
import { goalChartData, goalChartNote, goalLegend } from './goalSeries'
import { goalDetail, reserveGoal } from '@/test/goalFixtures'
import { fromDayNumber } from '@/utils/isoDate'

const noInflation = { syncEnabled: false, lastMonth: null }

describe('goal chart data', () => {
  it('shows the last year and as much ahead by default', () => {
    const data = goalChartData(goalDetail(), 'real', 'recent')

    expect(fromDayNumber(data.from)).toBe('2025-12-26')
    expect(fromDayNumber(data.to)).toBe('2027-12-26')
    expect(data.actual[0].y).toBe(272000)
    expect(data.target).toEqual({ value: 500000, label: 'objetivo' })
    expect(data.marker).toBeNull()
  })

  it('runs from the anchor to the end of the series up to the goal', () => {
    const data = goalChartData(goalDetail(), 'real', 'target')

    expect(fromDayNumber(data.from)).toBe('2025-01-01')
    expect(fromDayNumber(data.to)).toBe('2030-12-26')
  })

  it('ends today in nominal values, without projection', () => {
    for (const range of ['recent', 'target'] as const) {
      const data = goalChartData(goalDetail(), 'nominal', range)

      expect(fromDayNumber(data.to)).toBe('2026-12-26')
      expect(data.projection).toEqual([])
      expect(data.planned).toHaveLength(1)
      expect(data.actual[0].y).toBe(250000)
    }
  })

  it('keeps at least three months each way and marks a short history', () => {
    const data = goalChartData(
      goalDetail({
        goal: { ...goalDetail().goal, anchorDate: '2026-11-20' },
        firstRecordDate: '2026-11-20',
      }),
      'real',
      'recent',
    )

    expect(fromDayNumber(data.from)).toBe('2026-09-26')
    expect(data.marker?.label).toBe('registros desde 20/11/2026')
  })

  it('marks a goal created today', () => {
    const data = goalChartData(goalDetail({ firstRecordDate: null }), 'real', 'recent')

    expect(data.marker?.label).toBe('objetivo criado hoje')
  })

  it('plots a reserve in months over its whole history', () => {
    const data = goalChartData(
      goalDetail({ goal: reserveGoal(), planned: [], projection: [] }),
      'real',
      'recent',
    )

    expect(data.target).toEqual({ value: 12, label: 'objetivo: 12 meses' })
    expect(fromDayNumber(data.from)).toBe('2025-01-31')
    expect(fromDayNumber(data.to)).toBe('2026-12-26')
  })

  it('falls back to nominal values without inflation and survives an empty series', () => {
    const data = goalChartData(
      goalDetail({
        ipca: noInflation,
        actual: [{ date: '2026-12-26', real: null, nominal: 100 }],
        planned: [],
        projection: [],
      }),
      'real',
      'target',
    )
    const empty = goalChartData(
      goalDetail({ actual: [], planned: [], projection: [] }),
      'real',
      'recent',
    )

    expect(data.actual).toEqual([expect.objectContaining({ y: 100 })])
    expect(empty.actual).toEqual([])
  })
})

describe('goal chart note', () => {
  const published = 'Valores em reais de nov/26, o último mês de IPCA publicado.'

  it('explains the values shown', () => {
    expect(goalChartNote(goalDetail(), 'real')).toBe(
      `${published} A linha pontilhada é a projeção.`,
    )
    expect(goalChartNote(goalDetail({ projection: [] }), 'real')).toBe(published)
    expect(goalChartNote(goalDetail(), 'nominal')).toContain('não há projeção')
    expect(goalChartNote(goalDetail({ ipca: noInflation }), 'real')).toBe(
      'Valores nominais, sem descontar a inflação.',
    )
  })

  it('explains the months of a reserve', () => {
    expect(goalChartNote(goalDetail({ goal: reserveGoal() }), 'real')).toContain(
      'os dois corrigidos pelo IPCA',
    )
    expect(goalChartNote(goalDetail({ goal: reserveGoal(), ipca: noInflation }), 'real')).toContain(
      'sem descontar a inflação',
    )
  })
})

describe('goal legend', () => {
  const labels = (...parameters: Parameters<typeof goalLegend>) =>
    goalLegend(...parameters).map((entry) => entry.label)

  it('names what is compared today', () => {
    expect(labels(goalDetail(), 'real')).toEqual([
      'Realizado hoje',
      'Planejado para hoje',
      'Objetivo',
    ])
    expect(labels(goalDetail(), 'nominal')).toEqual([
      'Realizado hoje',
      'Planejado para hoje, corrigido pelo IPCA',
      'Objetivo, em dinheiro de hoje',
    ])
  })

  it('leaves out what does not exist', () => {
    const detail = goalDetail({ firstRecordDate: null, plannedToday: null, ipca: noInflation })

    expect(labels(detail, 'real')).toEqual(['Objetivo, em dinheiro de hoje'])
  })
})

describe('goal chart data with gaps', () => {
  it('starts at the first record without an anchor and skips unknown values', () => {
    const data = goalChartData(
      goalDetail({
        goal: { ...goalDetail().goal, anchorDate: null },
        actual: [
          { date: '2025-06-30', real: null, nominal: null },
          { date: '2026-12-26', real: 10, nominal: 10 },
        ],
        planned: [],
        projection: [],
      }),
      'real',
      'target',
    )
    const empty = goalChartData(
      goalDetail({
        goal: { ...goalDetail().goal, anchorDate: null },
        actual: [],
        planned: [],
        projection: [],
      }),
      'nominal',
      'target',
    )

    expect(fromDayNumber(data.from)).toBe('2025-06-30')
    expect(data.actual).toHaveLength(1)
    expect(empty.from).toBe(empty.to)
  })

  it('uses today for a reserve without records', () => {
    const data = goalChartData(
      goalDetail({ goal: reserveGoal(), actual: [], planned: [], projection: [] }),
      'real',
      'recent',
    )

    expect(data.from).toBe(data.to)
  })
})
