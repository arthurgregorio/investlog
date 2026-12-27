import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import IncomeTable from './IncomeTable.vue'
import { setPhoneViewport } from '@/test/viewport'
import type { IncomeRow } from '@/types'

const taxed: IncomeRow = {
  id: 'income-taxed',
  holdingId: 'holding-bank',
  ticker: 'BBAS3',
  holdingName: 'Banco do Brasil ON',
  walletId: 'wallet-stocks',
  walletName: 'Ações',
  walletCurrency: 'BRL',
  holdingStatus: 'COMPLETED',
  incomeDate: '2026-12-10',
  type: 'INTEREST_ON_EQUITY',
  grossAmount: 221,
  tax: 33.15,
  netAmount: 187.85,
}

const untaxed: IncomeRow = {
  ...taxed,
  id: 'income-untaxed',
  ticker: 'HGLG11',
  holdingStatus: 'ACTIVE',
  type: 'DIVIDEND',
  grossAmount: 33,
  tax: 0,
  netAmount: 33,
}

describe('IncomeTable on a phone', () => {
  it('stacks each payment in three cells, with gross and tax only when withheld', () => {
    setPhoneViewport(true)
    const wrapper = mount(IncomeTable, { props: { rows: [taxed, untaxed] } })

    expect(wrapper.find('thead').exists()).toBe(false)
    const rows = wrapper.findAll('[data-testid="income-row"]')
    const first = rows.find((row) => row.text().includes('BBAS3'))!
    const second = rows.find((row) => row.text().includes('HGLG11'))!
    expect(first.findAll('td')).toHaveLength(3)
    expect(first.text()).toContain('BBAS3')
    expect(first.text()).toContain('Vendida')
    expect(first.text()).toContain('Banco do Brasil ON · Ações')
    expect(first.text()).toContain('10/12/2026 · JCP')
    expect(first.text()).toContain('R$ 187,85')
    expect(first.text()).toContain('Bruto R$ 221,00')
    expect(first.text()).toContain('IR R$ 33,15')
    expect(second.text()).toContain('R$ 33,00')
    expect(second.text()).not.toContain('Bruto')
  })

  it('edits and removes from the row menu', async () => {
    setPhoneViewport(true)
    const wrapper = mount(IncomeTable, { props: { rows: [taxed] } })

    expect(wrapper.get('[data-testid="income-menu"]').attributes('aria-label')).toBe(
      'Ações do provento de BBAS3',
    )
    await wrapper.get('[data-testid="income-edit"]').trigger('click')
    await wrapper.get('[data-testid="income-remove"]').trigger('click')

    expect(wrapper.emitted('edit')).toEqual([[taxed]])
    expect(wrapper.emitted('remove')).toEqual([[taxed]])
  })
})
