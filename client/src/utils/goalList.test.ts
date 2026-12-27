import { describe, expect, it } from 'vitest'
import { goalIcon, goalOutlook, goalRowCaption, goalRowSubtitle, goalTypeLabel } from './goalList'
import { goalListEntry } from '@/test/goalFixtures'

const plain = (text: string) => text.replace(/\s/g, ' ')

const income = goalListEntry({
  type: 'MONTHLY_INCOME',
  currentValue: 36700,
  targetAmount: null,
  requiredAmount: 300000,
  monthlyIncome: 1500,
})

const reserve = goalListEntry({
  type: 'EMERGENCY_RESERVE',
  status: 'MISSING',
  targetAmount: null,
  coveredMonths: 8.1,
  coverageMonths: 12,
  missingMonths: 3.9,
  forecastMonth: null,
})

describe('goal row texts', () => {
  it('words each type', () => {
    expect(goalRowSubtitle(goalListEntry())).toBe('Patrimônio')
    expect(plain(goalRowSubtitle(income))).toBe('Renda mensal de R$ 1,5k')
    expect(goalRowSubtitle(reserve)).toBe('Reserva')
    expect(plain(goalRowCaption(goalListEntry()))).toBe('R$ 341,0k de R$ 500,0k')
    expect(plain(goalRowCaption(income))).toBe('patrimônio necessário: R$ 36,7k de R$ 300,0k')
    expect(goalRowCaption(reserve)).toBe('8,1 de 12 meses')
    expect(goalIcon('NET_WORTH')).toBe('flag-checkered')
    expect(goalTypeLabel('MONTHLY_INCOME')).toBe('Renda mensal')
  })

  it('reads absent figures as zero', () => {
    const bare = { targetAmount: null, requiredAmount: null, monthlyIncome: null }

    expect(plain(goalRowSubtitle({ ...income, ...bare }))).toBe('Renda mensal de R$ 0,00')
    expect(plain(goalRowCaption({ ...income, ...bare }))).toContain('de R$ 0,00')
    expect(plain(goalRowCaption(goalListEntry(bare)))).toContain('de R$ 0,00')
    expect(goalRowCaption({ ...reserve, coveredMonths: null, coverageMonths: null })).toBe(
      '0 de 0 meses',
    )
    expect(goalOutlook({ ...reserve, missingMonths: null }).value).toBe('menos de 0,1 mês')
    expect(goalOutlook({ ...reserve, missingMonths: 0 }).value).toBe('menos de 0,1 mês')
  })
})

describe('goal outlook', () => {
  it.each([
    ['AHEAD', 'No ritmo', 'is-success'],
    ['ON_TRACK', 'No ritmo', 'is-success'],
    ['BEHIND', 'Abaixo do planejado', 'is-warning'],
    ['UNREACHABLE', 'Fora de alcance', 'is-warning'],
  ] as const)('tags %s', (status, label, type) => {
    expect(goalOutlook(goalListEntry({ status })).tag).toEqual({ label, type })
  })

  it('shows the forecast month, or says there is none', () => {
    expect(goalOutlook(goalListEntry())).toMatchObject({ label: 'Previsão', value: 'dez/30' })
    expect(goalOutlook(goalListEntry({ forecastMonth: null, status: 'NONE' }))).toEqual({
      label: 'Previsão',
      value: 'Sem previsão',
      tag: null,
    })
    expect(goalOutlook(goalListEntry({ status: 'REACHED' })).value).toBe('Alcançado')
  })

  it('says what a reserve misses or that it is complete', () => {
    expect(goalOutlook(reserve)).toEqual({ label: 'Falta', value: '3,9 meses', tag: null })
    expect(goalOutlook({ ...reserve, status: 'REACHED' })).toEqual({
      label: null,
      value: 'Completa',
      tag: null,
    })
  })
})
