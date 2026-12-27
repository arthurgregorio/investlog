import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createMemoryHistory, createRouter } from 'vue-router'
import WalletsView from './WalletsView.vue'
import { useCurrencyStore } from '@/stores/currency'
import { useWalletsStore } from '@/stores/wallets'
import { ModalKey } from '@/composables/useModals'
import type { WalletResponse } from '@/types'
import { walletResponse } from '@/test/walletResponseFixture'

vi.mock('@/api/wallets', () => ({ walletsApi: { findAll: vi.fn() } }))

function walletOf(id: string, name: string): WalletResponse {
  return walletResponse({
    id,
    name,
    holdingCount: 1,
    totalInvested: 1000,
    currentValue: 1100,
    gain: 100,
    gainPct: 10,
  })
}

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

async function mountView(wallets: WalletResponse[]) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/wallets', name: 'wallets', component: WalletsView },
      {
        path: '/wallets/conciliar',
        name: 'cash-reconciliation',
        component: { template: '<div />' },
      },
      { path: '/wallets/:id', name: 'wallet-detail', component: { template: '<div />' } },
      { path: '/investments', name: 'investments', component: { template: '<div />' } },
    ],
  })
  router.push('/wallets')
  await router.isReady()

  const pinia = createTestingPinia()
  const walletsStore = useWalletsStore()
  walletsStore.wallets = wallets
  walletsStore.loaded = true
  vi.mocked(useCurrencyStore().convert).mockImplementation((amount) => amount)

  const modals = {
    openAddInvestment: vi.fn(),
    openCreateWallet: vi.fn(),
    openPasswordChange: vi.fn(),
    openTrustedDevices: vi.fn(),
  }
  const wrapper = mount(WalletsView, {
    global: { plugins: [pinia, router], provide: { [ModalKey as symbol]: modals } },
  })
  await flushPromises()
  return { wrapper, router, modals }
}

describe('WalletsView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('renders one card per wallet and offers no move action', async () => {
    const { wrapper } = await mountView([walletOf('wallet-1', 'Um'), walletOf('wallet-2', 'Dois')])

    expect(
      wrapper.findAll('[data-testid="entity-card"]:not([data-testid="wallet-add"])'),
    ).toHaveLength(2)
    expect(wrapper.text()).toContain('Um')
    expect(wrapper.text()).toContain('Dois')
    expect(wrapper.find('[data-testid="open-move"]').exists()).toBe(false)
  })

  it('opens the wallet detail from the details button', async () => {
    const { wrapper, router } = await mountView([walletOf('wallet-1', 'Um')])

    await wrapper.find('[aria-label="Detalhes da carteira"]').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('wallet-detail')
    expect(router.currentRoute.value.params.id).toBe('wallet-1')
  })

  it('lists the wallet investments from the foot link', async () => {
    const { wrapper, router } = await mountView([walletOf('wallet-1', 'Um')])

    await wrapper
      .findAll('button')
      .find((button) => button.text() === 'Ver investimentos')!
      .trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('investments')
    expect(router.currentRoute.value.query).toEqual({ filter: 'STOCKS', walletId: 'wallet-1' })
  })

  it('opens the create wallet modal from the add tile', async () => {
    const { wrapper, modals } = await mountView([walletOf('wallet-1', 'Um')])

    await wrapper.find('[data-testid="wallet-add"]').trigger('click')

    expect(modals.openCreateWallet).toHaveBeenCalledTimes(1)
  })

  it('offers a first wallet from the empty state when there are none', async () => {
    const { wrapper, modals } = await mountView([])

    expect(wrapper.find('[data-testid="entity-grid"]').exists()).toBe(false)

    await wrapper.get('[data-testid="empty-state"] button').trigger('click')

    expect(modals.openCreateWallet).toHaveBeenCalledTimes(1)
  })

  it('shows the loading overlay only while the wallets store is loading', async () => {
    const { wrapper } = await mountView([walletOf('wallet-1', 'Um')])
    const walletsStore = useWalletsStore()

    expect(wrapper.find('.loading-overlay').exists()).toBe(false)

    walletsStore.loading = true
    await flushPromises()
    expect(wrapper.findAll('.loading-overlay')).toHaveLength(1)

    walletsStore.loading = false
    await flushPromises()
    expect(wrapper.find('.loading-overlay').exists()).toBe(false)
  })

  describe('cash reconciliation banner', () => {
    it('stays hidden while every wallet with cash is reconciled', async () => {
      const { wrapper } = await mountView([
        { ...walletOf('wallet-1', 'Um'), cash: 500 },
        { ...walletOf('wallet-2', 'Dois'), cashReconciled: false },
      ])

      expect(wrapper.find('[data-testid="cash-reconciliation-banner"]').exists()).toBe(false)
    })

    it('counts the unreconciled wallets and their cash in the display currency', async () => {
      const { wrapper } = await mountView([
        { ...walletOf('wallet-1', 'Um'), cash: 500, cashReconciled: false },
        { ...walletOf('wallet-2', 'Dois'), currency: 'USD', cash: 100, cashReconciled: false },
      ])

      expect(wrapper.get('[data-testid="cash-reconciliation-banner"]').text()).toContain(
        '2 carteiras têm caixa de resgates antigos · R$ 600,00',
      )
      expect(useCurrencyStore().convert).toHaveBeenCalledWith(100, 'USD')
      expect(
        wrapper.get('[data-testid="cash-reconciliation-banner"]').text().replace(/\s+/g, ' '),
      ).toContain('esse valor conta como caixa nestas carteiras e como dinheiro novo')
    })

    it('uses the singular for one wallet and opens the reconciliation page', async () => {
      const { wrapper, router } = await mountView([
        { ...walletOf('wallet-1', 'Um'), cash: 500, cashReconciled: false },
      ])

      expect(wrapper.get('[data-testid="cash-reconciliation-banner"]').text()).toContain(
        '1 carteira tem caixa de resgates antigos',
      )
      expect(
        wrapper.get('[data-testid="cash-reconciliation-banner"]').text().replace(/\s+/g, ' '),
      ).toContain('esse valor conta como caixa nesta carteira e como dinheiro novo')
      await wrapper.get('[data-testid="cash-reconciliation-open"]').trigger('click')
      await flushPromises()

      expect(router.currentRoute.value.name).toBe('cash-reconciliation')
    })
  })
})

describe('WalletsView load failure', () => {
  it('shows the error in place of the content and retries', async () => {
    const { wrapper } = await mountView([])
    const walletsStore = useWalletsStore()
    walletsStore.error = new Error('500')
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
    expect(wrapper.text()).not.toContain('Nenhuma carteira ainda')

    vi.mocked(walletsStore.load).mockClear()
    await wrapper.get('[data-testid="load-error"] button').trigger('click')

    expect(walletsStore.load).toHaveBeenCalledOnce()
  })
})
