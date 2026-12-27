import { describe, expect, it } from 'vitest'
import { mount } from '@vue/test-utils'
import ReinvestmentsTable from './ReinvestmentsTable.vue'
import { setPhoneViewport } from '@/test/viewport'
import type { ReinvestmentRow } from '@/types'

const sameWallet: ReinvestmentRow = {
  id: 'reinvestment-crypto',
  reinvestmentDate: '2026-12-01',
  quantity: 1,
  grossAmount: 2328.3,
  fees: 0,
  taxes: 0,
  amount: 2328.3,
  profit: 195.8,
  currency: 'BRL',
  source: {
    name: 'Ethereum',
    ticker: 'ETH',
    walletId: 'wallet-crypto',
    walletName: 'Cripto',
    holdingId: 'holding-1',
    kind: 'STOCKS',
  },
  destination: {
    name: 'Bitcoin',
    ticker: 'BTC',
    walletId: 'wallet-crypto',
    walletName: 'Cripto',
    holdingId: 'holding-1',
    kind: 'STOCKS',
  },
}

const acrossWallets: ReinvestmentRow = {
  ...sameWallet,
  id: 'reinvestment-fund',
  profit: -12,
  source: {
    name: 'Fundo RF',
    ticker: null,
    walletId: 'wallet-funds',
    walletName: 'Fundos',
    holdingId: 'holding-1',
    kind: 'STOCKS',
  },
  destination: {
    name: 'XP Log',
    ticker: 'XPLG11',
    walletId: 'wallet-stocks',
    walletName: 'Ações',
    holdingId: 'holding-1',
    kind: 'STOCKS',
  },
}

describe('ReinvestmentsTable on a phone', () => {
  it('shows source and destination, their wallets, the date, the amount and the result', () => {
    setPhoneViewport(true)
    const wrapper = mount(ReinvestmentsTable, { props: { rows: [sameWallet, acrossWallets] } })

    expect(wrapper.find('thead').exists()).toBe(false)
    const rows = wrapper.findAll('[data-testid="reinvestment-row"]')
    const first = rows.find((row) => row.text().includes('ETH'))!
    const second = rows.find((row) => row.text().includes('Fundo RF'))!
    expect(first.findAll('td')).toHaveLength(2)
    expect(first.text()).toContain('ETH')
    expect(first.text()).toContain('BTC')
    expect(first.text()).toContain('Cripto')
    expect(first.text()).not.toContain('Cripto → Cripto')
    expect(first.text()).toContain('01/12/2026')
    expect(first.text()).toContain('R$ 2.328,30')
    const gain = first.get('[data-testid="reinvestment-result"]')
    expect(gain.text()).toBe('+R$ 195,80')
    expect(gain.classes()).toContain('gl-up')
    expect(second.text()).toContain('Fundo RF')
    expect(second.text()).toContain('Fundos → Ações')
    const loss = second.get('[data-testid="reinvestment-result"]')
    expect(loss.text()).toBe('−R$ 12,00')
    expect(loss.classes()).toContain('gl-down')
  })
})
