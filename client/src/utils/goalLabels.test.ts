import { describe, expect, it } from 'vitest'
import { goalSubtitle, goalTitle, monthsLabel } from './goalLabels'
import { goal, incomeGoal, reserveGoal } from '@/test/goalFixtures'

function plain(text: string) {
  return text.replace(/\s/g, ' ')
}

describe('goal labels', () => {
  it('titles each type of goal', () => {
    expect(plain(goalTitle(goal()))).toBe('Patrimônio de R$ 500.000')
    expect(plain(goalTitle(incomeGoal({ monthlyIncome: 1500.5 })))).toBe(
      'Renda de R$ 1.500,50 por mês',
    )
    expect(goalTitle(reserveGoal())).toBe('Reserva de 12 meses')
    expect(goalTitle(reserveGoal({ coverageMonths: 1 }))).toBe('Reserva de 1 mês')
  })

  it('subtitles the form with the strategy', () => {
    expect(goalSubtitle('EMERGENCY_RESERVE', 'Longo prazo')).toBe(
      'Longo prazo · quantos meses do seu custo de vida ela cobre.',
    )
  })

  it('writes months with their unit', () => {
    expect(monthsLabel(3.9)).toBe('3,9 meses')
  })
})

describe('goal titles without figures', () => {
  it.each(['NET_WORTH', 'MONTHLY_INCOME', 'EMERGENCY_RESERVE'] as const)(
    'reads %s as zero',
    (type) => {
      const bare = {
        ...goal(),
        type,
        targetAmount: null,
        monthlyIncome: null,
        coverageMonths: null,
      }

      expect(goalTitle(bare)).toContain('0')
    },
  )
})
