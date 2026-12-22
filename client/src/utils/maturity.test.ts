import { describe, expect, it } from 'vitest'
import {
  compareMaturityDates,
  maturityDateText,
  maturityText,
  maturityToneClass,
  nameWithMaturity,
  type Maturity,
} from './maturity'

const undated: Maturity = { maturityDate: null, daysToMaturity: null }

function maturingIn(daysToMaturity: number): Maturity {
  return { maturityDate: '2027-01-15', daysToMaturity }
}

describe('maturityText', () => {
  it.each<[number, string]>([
    [31, 'Vence em 15/01/2027'],
    [30, 'Vence em 15/01/2027 · 30 dias'],
    [1, 'Vence em 15/01/2027 · 1 dia'],
    [0, 'Vence hoje'],
    [-1, 'Vencido em 15/01/2027'],
  ])('reads %i days to maturity', (days, text) => {
    expect(maturityText(maturingIn(days))).toBe(text)
  })

  it('has no text without a date', () => {
    expect(maturityText(undated)).toBeNull()
  })
})

describe('maturityDateText', () => {
  it('keeps the date on the day itself, with no count', () => {
    expect(maturityDateText(maturingIn(0))).toBe('Vence em 15/01/2027')
    expect(maturityDateText(maturingIn(5))).toBe('Vence em 15/01/2027')
  })
})

describe('maturityToneClass', () => {
  it.each<[number, string]>([
    [31, ''],
    [30, 'has-text-warning-on-scheme has-text-weight-semibold'],
    [0, 'has-text-warning-on-scheme has-text-weight-semibold'],
    [-1, 'has-text-danger-on-scheme has-text-weight-semibold'],
  ])('tones %i days to maturity', (days, classes) => {
    expect(maturityToneClass(maturingIn(days))).toBe(classes)
  })

  it('leaves an undated fund plain', () => {
    expect(maturityToneClass(undated)).toBe('')
  })
})

describe('nameWithMaturity', () => {
  it('adds the date after the name in lower case', () => {
    expect(nameWithMaturity('CDB', maturingIn(3))).toBe('CDB · vence em 15/01/2027')
    expect(nameWithMaturity('LCI', maturingIn(-3))).toBe('LCI · vencido em 15/01/2027')
  })

  it('keeps the bare name without a date', () => {
    expect(nameWithMaturity('CDB', undated)).toBe('CDB')
  })
})

describe('compareMaturityDates', () => {
  it('puts the earlier date first and undated funds last', () => {
    const later: Maturity = { maturityDate: '2029-05-18', daysToMaturity: 900 }

    expect([undated, later, maturingIn(25)].sort(compareMaturityDates)).toEqual([
      maturingIn(25),
      later,
      undated,
    ])
  })
})
