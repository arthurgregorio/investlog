import { describe, expect, it } from 'vitest'
import { goalCaption, goalCards, goalTag, targetAmountOf } from './goalProgress'
import { goal, goalDetail, incomeGoal, reserveGoal } from '@/test/goalFixtures'
import type { GoalDetail } from '@/types'

const plain = (text: string) => text.replace(/\s/g, ' ')

function cardOf(detail: GoalDetail, key: string) {
  const card = goalCards(detail).find((candidate) => candidate.key === key)!
  return { ...card, value: plain(card.value), foot: plain(card.foot) }
}

describe('goal tag', () => {
  it.each([
    ['REACHED', 'Objetivo alcançado', 'is-success'],
    ['AHEAD', 'R$ 24,0k acima do planejado', 'is-success'],
    ['BEHIND', 'R$ 24,0k abaixo do planejado', 'is-warning'],
    ['ON_TRACK', 'No ritmo', 'is-success'],
    ['UNREACHABLE', 'Fora de alcance', 'is-warning'],
  ] as const)('labels %s', (status, label, type) => {
    const tag = goalTag(goalDetail({ status }))!

    expect(plain(tag.label)).toBe(label)
    expect(tag.type).toBe(type)
  })

  it('counts the months a reserve still misses', () => {
    const reserve = (missingMonths: number) =>
      goalTag(goalDetail({ goal: reserveGoal(), status: 'MISSING', missingMonths }))!.label

    expect(reserve(3.9)).toBe('Faltam 3,9 meses')
    expect(reserve(1)).toBe('Falta 1 mês')
    expect(reserve(0)).toBe('Falta menos de 0,1 mês')
  })

  it('calls a full reserve complete', () => {
    expect(goalTag(goalDetail({ goal: reserveGoal(), status: 'REACHED' }))!.label).toBe(
      'Reserva completa',
    )
  })

  it('has no tag without a status to report', () => {
    expect(goalTag(goalDetail({ status: 'NONE' }))).toBeNull()
  })
})

describe('goal caption', () => {
  it('describes each type', () => {
    expect(plain(goalCaption(goal(), null))).toBe(
      'R$ 2.000 por mês · 4% a.a. acima da inflação · desde jan/25',
    )
    expect(plain(goalCaption(incomeGoal(), 300000))).toBe(
      'Precisa de R$ 300.000 a 6% a.a. · R$ 1.000 por mês · 5% a.a. acima da inflação · desde jan/25',
    )
    expect(plain(goalCaption(reserveGoal(), 96000))).toBe('Custo de vida de R$ 8.000 por mês')
  })
})

describe('forecast card', () => {
  it.each([
    ['2030-12', '2031-08', '8 meses antes do planejado (ago/31)'],
    ['2031-09', '2031-08', '1 mês depois do planejado (ago/31)'],
    ['2031-08', '2031-08', 'no prazo planejado'],
  ])('compares %s with %s', (forecastMonth, plannedMonth, foot) => {
    expect(cardOf(goalDetail({ forecastMonth, plannedMonth }), 'forecast').foot).toBe(foot)
  })

  it('does not compare without a planned month or a status', () => {
    const expected = 'com o aporte e a taxa planejados'

    expect(cardOf(goalDetail({ plannedMonth: null }), 'forecast').foot).toBe(expected)
    expect(cardOf(goalDetail({ status: 'NONE' }), 'forecast').foot).toBe(expected)
  })

  it('says when there is no forecast or the goal is reached', () => {
    expect(cardOf(goalDetail({ forecastMonth: null }), 'forecast').value).toBe('Sem previsão')
    expect(cardOf(goalDetail({ status: 'REACHED' }), 'forecast').value).toBe('Alcançado')
  })
})

describe('return card', () => {
  it('breaks the real return down', () => {
    expect(cardOf(goalDetail(), 'return')).toMatchObject({
      value: '+9,82%',
      foot: 'nominal +19,79% · IPCA 9,08% · desde jan/25',
    })
  })

  it('keeps the sign of an accumulated deflation', () => {
    expect(cardOf(goalDetail({ inflation: -0.5 }), 'return').foot).toContain('IPCA −0,50%')
  })

  it('says when a reserve is only a fraction of a month short', () => {
    const detail = goalDetail({
      goal: reserveGoal(),
      status: 'MISSING',
      currentValue: 95900,
      coveredMonths: 12,
      missingMonths: 0,
    })

    expect(cardOf(detail, 'months').value).toBe('12 de 12')
    expect(cardOf(detail, 'months').foot).toBe(
      'R$ 95,9k guardados · R$ 8,0k por mês · falta menos de 0,1 mês',
    )
  })

  it('leaves the nominal figure out of an income goal and marks a loss', () => {
    const card = cardOf(goalDetail({ goal: incomeGoal(), realReturn: -2 }), 'return')

    expect(card.foot).toBe('IPCA 9,08% · desde jan/25')
    expect(card.valueClass).toBe('gl-down')
  })

  it.each([
    [{ syncEnabled: false, lastMonth: null }, 'Sem a série do IPCA'],
    [{ syncEnabled: true, lastMonth: null }, 'Aguardando a série do IPCA'],
    [{ syncEnabled: true, lastMonth: '2026-11' }, 'Disponível após o primeiro registro'],
  ])('explains a missing return %o', (ipca, foot) => {
    expect(cardOf(goalDetail({ realReturn: null, ipca }), 'return')).toMatchObject({
      value: '—',
      foot,
    })
  })
})

describe('other cards', () => {
  it('shows what an income goal received', () => {
    const detail = goalDetail({
      goal: incomeGoal(),
      requiredAmount: 300000,
      averageMonthlyIncome: 100.67,
    })

    expect(cardOf(detail, 'income')).toMatchObject({
      value: 'R$ 100,67',
      foot: 'média de 12 meses · objetivo R$ 1,5k',
    })
    expect(cardOf(detail, 'progress').foot).toBe('R$ 341,0k de R$ 300,0k')
  })

  it('shows what a reserve holds and misses', () => {
    const detail = goalDetail({
      goal: reserveGoal(),
      currentValue: 64550,
      requiredAmount: 96000,
      coveredMonths: 8.1,
      missingAmount: 31450,
    })

    expect(cardOf(detail, 'months').foot).toBe('R$ 64,5k guardados · R$ 8,0k por mês')
    expect(cardOf(detail, 'missing')).toMatchObject({
      value: 'R$ 31,4k',
      foot: 'para chegar a R$ 96,0k',
    })
  })
})

describe('missing figures', () => {
  const bare = (type: GoalDetail['goal']['type']): GoalDetail =>
    goalDetail({
      goal: {
        ...goal(),
        type,
        targetAmount: null,
        monthlyContribution: null,
        realReturn: null,
        monthlyIncome: null,
        incomeYield: null,
        monthlyCost: null,
        coverageMonths: null,
      },
      requiredAmount: null,
      plannedToday: null,
      missingMonths: null,
      coveredMonths: null,
      missingAmount: null,
      averageMonthlyIncome: null,
      nominalReturn: null,
      inflation: null,
    })

  it('reads them as zero', () => {
    const reserve = bare('EMERGENCY_RESERVE')

    expect(targetAmountOf(reserve)).toBe(0)
    expect(plain(goalTag({ ...reserve, status: 'MISSING' })!.label)).toBe('Falta menos de 0,1 mês')
    expect(plain(goalTag(reserve)!.label)).toBe('R$ 341,0k acima do planejado')
    expect(plain(goalCaption(reserve.goal, null))).toContain('R$ 0 por mês')
    expect(cardOf(reserve, 'months').value).toBe('0 de 0')
    expect(cardOf(reserve, 'missing').value).toBe('R$ 0,00')
    expect(plain(goalCaption(bare('MONTHLY_INCOME').goal, null))).toContain('Precisa de R$ 0 a 0%')
    expect(cardOf(bare('MONTHLY_INCOME'), 'income').value).toBe('R$ 0,00')
    expect(cardOf(bare('NET_WORTH'), 'return').foot).toContain('nominal')
  })
})
