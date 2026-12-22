import { describe, expect, it } from 'vitest'
import { toLedgerRow } from '@/utils/holdingLedger'
import type { HoldingLedgerEntry } from '@/types'

function entryOf(overrides: Partial<HoldingLedgerEntry> = {}): HoldingLedgerEntry {
  return {
    id: 'entry-1',
    type: 'PURCHASE',
    date: '2026-01-12',
    quantity: 300,
    unitPrice: 25.1,
    grossAmount: null,
    fees: null,
    taxes: null,
    netAmount: 7530,
    profit: null,
    incomeType: null,
    ...overrides,
  }
}

describe('toLedgerRow', () => {
  it('keeps a purchase positive, with its net amount and no costs', () => {
    expect(toLedgerRow(entryOf())).toEqual({
      id: 'entry-1',
      type: 'PURCHASE',
      date: '2026-01-12',
      quantity: 300,
      unitPrice: 25.1,
      costs: null,
      amount: 7530,
      profit: null,
      incomeType: null,
      grossAmount: null,
      tax: null,
    })
  })

  it.each(['WITHDRAWAL', 'REINVESTMENT'] as const)(
    'signs the quantity of a %s and adds up its costs',
    (type) => {
      const row = toLedgerRow(
        entryOf({ type, quantity: 150, fees: 10, taxes: 120, netAmount: 4445, profit: 206 }),
      )

      expect(row.quantity).toBe(-150)
      expect(row.costs).toBe(130)
      expect(row.tax).toBeNull()
      expect(row.amount).toBe(4445)
      expect(row.profit).toBe(206)
    },
  )

  it('counts a missing fee or tax of an exit as zero', () => {
    expect(toLedgerRow(entryOf({ type: 'WITHDRAWAL' })).costs).toBe(0)
  })

  it('leaves the quantity of a fund exit empty', () => {
    expect(toLedgerRow(entryOf({ type: 'WITHDRAWAL', quantity: null })).quantity).toBeNull()
  })

  it('shows no costs for a payment, although it has a tax', () => {
    const row = toLedgerRow(
      entryOf({
        type: 'INCOME',
        quantity: null,
        unitPrice: null,
        grossAmount: 364,
        taxes: 54.6,
        netAmount: 309.4,
        incomeType: 'INTEREST_ON_EQUITY',
      }),
    )

    expect(row.costs).toBeNull()
    expect(row.amount).toBe(309.4)
    expect(row.grossAmount).toBe(364)
    expect(row.tax).toBe(54.6)
    expect(row.incomeType).toBe('INTEREST_ON_EQUITY')
  })
})
