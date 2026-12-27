import { describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import WalletCard from './WalletCard.vue'
import { useCurrencyStore } from '@/stores/currency'
import type { WalletResponse } from '@/types'
import { walletResponse } from '@/test/walletResponseFixture'

function walletOf(overrides: Partial<WalletResponse> = {}): WalletResponse {
  return walletResponse({
    name: 'Principal',
    kind: 'CRYPTO',
    currency: 'USD',
    holdingCount: 3,
    totalInvested: 1000,
    currentValue: 1200,
    gain: 200,
    gainPct: 20,
    ...overrides,
  })
}

function mountCard(wallet: WalletResponse) {
  const pinia = createTestingPinia()
  const currencyStore = useCurrencyStore()
  currencyStore.displayCurrency = 'BRL'
  vi.mocked(currencyStore.convert).mockImplementation((amount) => amount * 5)
  return mount(WalletCard, { props: { wallet }, global: { plugins: [pinia] } })
}

describe('WalletCard', () => {
  it('shows the wallet identity with its kind tag and currency chip', () => {
    const wrapper = mountCard(walletOf())

    expect(wrapper.get('[data-testid="entity-name"]').text()).toBe('Principal')
    expect(wrapper.get('[data-testid="type-tag"]').classes()).toContain('tt-crypto')
    expect(wrapper.get('[data-testid="currency-chip"]').text()).toBe('USD')
    expect(wrapper.find('[data-testid="wallet-stripe"]').exists()).toBe(true)
  })

  it('shows the invested and current values converted to the display currency', () => {
    const wrapper = mountCard(walletOf())

    expect(wrapper.get('[data-testid="wallet-invested"]').text()).toContain('5.000,00')
    expect(wrapper.get('[data-testid="result-value"]').text()).toContain('6.000,00')
    expect(wrapper.get('[data-testid="wallet-count"]').text()).toBe('3 ativos')
  })

  it('shows a dash for an unpriced wallet and the singular asset count', () => {
    const wrapper = mountCard(walletOf({ currentValue: null, gain: null, holdingCount: 1 }))

    expect(wrapper.get('[data-testid="result-value"]').text()).toBe('—')
    expect(wrapper.get('[data-testid="wallet-count"]').text()).toBe('1 ativo')
  })

  it('emits open from the details button and show-investments from the foot link', async () => {
    const wrapper = mountCard(walletOf())

    await wrapper.get('[aria-label="Detalhes da carteira"]').trigger('click')
    await wrapper
      .findAll('button')
      .find((button) => button.text() === 'Ver investimentos')!
      .trigger('click')

    expect(wrapper.emitted('open')).toHaveLength(1)
    expect(wrapper.emitted('show-investments')).toHaveLength(1)
  })

  it('tags a wallet with cash as "$$ disponível" without showing the amount', () => {
    expect(mountCard(walletOf()).find('[data-testid="wallet-cash-tag"]').exists()).toBe(false)

    const wrapper = mountCard(walletOf({ cash: 987.65 }))

    expect(wrapper.get('[data-testid="wallet-cash-tag"]').text()).toBe('$$ disponível')
    expect(wrapper.text()).not.toContain('987,65')
  })
})
