import { describe, expect, it } from 'vitest'
import { fmt } from './useFormat'

describe('fmt.symbol', () => {
  it('maps known currencies to their symbol', () => {
    expect(fmt.symbol('BRL')).toBe('R$')
    expect(fmt.symbol('USD')).toBe('US$')
    expect(fmt.symbol('EUR')).toBe('€')
  })

  it('defaults to BRL and falls back to the code for an unknown currency', () => {
    expect(fmt.symbol()).toBe('R$')
    expect(fmt.symbol('JPY')).toBe('JPY ')
  })
})

describe('fmt.money', () => {
  it('formats positive, negative and zero values with two decimals', () => {
    expect(fmt.money(1234.5)).toBe('R$ 1.234,50')
    expect(fmt.money(-1234.5)).toBe('R$ -1.234,50')
    expect(fmt.money(0)).toBe('R$ 0,00')
  })

  it('abbreviates negative values by magnitude when compact', () => {
    expect(fmt.money(-2500, 'BRL', { compact: true })).toBe('R$ -2,5k')
    expect(fmt.money(-3_400_000, 'USD', { compact: true })).toBe('US$ -3,4M')
  })
})

describe('fmt.moneySigned', () => {
  it('prefixes a plus for positive values and zero', () => {
    expect(fmt.moneySigned(10)).toBe('+R$ 10,00')
    expect(fmt.moneySigned(0)).toBe('+R$ 0,00')
  })

  it('prefixes a minus sign for negative values and drops the raw sign', () => {
    expect(fmt.moneySigned(-10)).toBe('−R$ 10,00')
  })

  it('forwards the currency and compact option', () => {
    expect(fmt.moneySigned(-2500, 'USD', { compact: true })).toBe('−US$ 2,5k')
  })
})

describe('fmt.percentage and fmt.percentageSigned', () => {
  it('formats the magnitude with two decimals', () => {
    expect(fmt.percentage(12.345)).toBe('12,35%')
    expect(fmt.percentage(-12.3)).toBe('12,30%')
    expect(fmt.percentage(0)).toBe('0,00%')
    expect(fmt.decimal(-7.857)).toBe('7,86')
  })

  it('signs positive, negative and zero values', () => {
    expect(fmt.percentageSigned(5)).toBe('+5,00%')
    expect(fmt.percentageSigned(-5)).toBe('−5,00%')
    expect(fmt.percentageSigned(0)).toBe('+0,00%')
  })
})

describe('fmt.quantity', () => {
  it('prints integers without decimals', () => {
    expect(fmt.quantity(100)).toBe('100')
    expect(fmt.quantity(0)).toBe('0')
    expect(fmt.quantity(-3)).toBe('-3')
  })

  it('prints fractions with up to eight decimals in pt-BR', () => {
    expect(fmt.quantity(0.5)).toBe('0,5')
    expect(fmt.quantity(0.123456789)).toBe('0,12345679')
    expect(fmt.quantity(-1.25)).toBe('-1,25')
  })
})

describe('fmt dates', () => {
  it('formats an ISO date as dd/MM/yyyy', () => {
    expect(fmt.date('2026-03-07')).toBe('07/03/2026')
    expect(fmt.date('2025-12-31')).toBe('31/12/2025')
  })

  it('formats a Date as dd/MM/yyyy', () => {
    expect(fmt.calendarDate(new Date(2026, 11, 1))).toBe('01/12/2026')
  })

  it('formats an instant as dd/MM/yyyy às HH:mm in the local time zone', () => {
    expect(fmt.dateTime(new Date(2026, 11, 1, 14, 30).toISOString())).toBe('01/12/2026 às 14:30')
    expect(fmt.dateTime(new Date(2026, 2, 7, 0, 5).toISOString())).toBe('07/03/2026 às 00:05')
  })

  it('formats an ISO date as month abbreviation and two-digit year', () => {
    expect(fmt.dateShort('2026-03-07')).toBe('mar/26')
    expect(fmt.dateShort('2025-12-31')).toBe('dez/25')
  })
})

describe('fmt.money compact abbreviation', () => {
  it('formats values under 1,000 normally even when compact is requested', () => {
    expect(fmt.money(234.5, 'BRL', { compact: true })).toBe('R$ 234,50')
  })

  it('abbreviates values >= 1,000 to thousands with one decimal and a k suffix', () => {
    expect(fmt.money(1234.5, 'BRL', { compact: true })).toBe('R$ 1,2k')
  })

  it('abbreviates values >= 1,000,000 to one decimal with an M suffix', () => {
    expect(fmt.money(1234000, 'BRL', { compact: true })).toBe('R$ 1,2M')
  })

  it('does not abbreviate when compact is not requested', () => {
    expect(fmt.money(239000, 'BRL')).toBe('R$ 239.000,00')
  })
})
