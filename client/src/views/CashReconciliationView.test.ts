import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createRouter, createMemoryHistory } from 'vue-router'
import CashReconciliationView from './CashReconciliationView.vue'
import CashReconciliationCard from '@/components/wallets/CashReconciliationCard.vue'
import { cashApi } from '@/api/cash'
import { useRatesStore } from '@/stores/rates'
import { useWalletsStore } from '@/stores/wallets'
import type { CashReconciliation } from '@/types'

vi.mock('@/api/cash', () => ({
  cashApi: { findReconciliation: vi.fn(), withdrawToBank: vi.fn(), markReconciled: vi.fn() },
}))

function reconciliationOf(walletId: string, walletName: string): CashReconciliation {
  return {
    walletId,
    walletName,
    kind: 'STOCKS',
    currency: 'BRL',
    cash: 500,
    sources: [
      {
        resultId: `${walletId}-result`,
        date: '2026-10-01',
        holdingName: 'Vale',
        ticker: 'VALE3',
        amount: 500,
        type: 'WITHDRAWAL',
        incomeType: null,
      },
    ],
    suggestion: null,
  }
}

async function mountView(pending: CashReconciliation[][]) {
  pending.forEach((reconciliations) =>
    vi.mocked(cashApi.findReconciliation).mockResolvedValueOnce(reconciliations),
  )
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/overview', name: 'overview', component: { template: '<div />' } },
      { path: '/wallets', name: 'wallets', component: { template: '<div />' } },
      {
        path: '/wallets/conciliar',
        name: 'cash-reconciliation',
        component: CashReconciliationView,
      },
    ],
  })
  await router.push('/wallets/conciliar')
  const wrapper = mount(CashReconciliationView, {
    global: { plugins: [createTestingPinia(), router] },
  })
  await flushPromises()
  return { wrapper, router }
}

async function toBankLine(wrapper: VueWrapper, index: number, amount: string) {
  const line = wrapper.findAll('[data-testid="reconciliation-line"]')[index]!
  await line
    .findAll('button')
    .find((button) => button.text() === 'Banco')!
    .trigger('click')
  await line.get('input[inputmode="numeric"]').setValue(`${amount}00`)
}

afterEach(() => {
  vi.clearAllMocks()
})

describe('CashReconciliationView', () => {
  it('loads the wallets, the rates and one card per wallet left to reconcile', async () => {
    const { wrapper } = await mountView([
      [reconciliationOf('wallet-1', 'Ações EUA'), reconciliationOf('wallet-2', 'Fundos')],
    ])

    expect(useWalletsStore().load).toHaveBeenCalled()
    expect(useRatesStore().load).toHaveBeenCalled()
    expect(wrapper.findAllComponents(CashReconciliationCard)).toHaveLength(2)
    expect(wrapper.get('[data-testid="reconciliation-progress"]').text()).toContain(
      '0 de 2 carteiras conciliadas',
    )
    expect(wrapper.find('[data-testid="reconciliation-done"]').exists()).toBe(false)
  })

  it('advances the progress and reloads after a wallet is registered', async () => {
    const { wrapper } = await mountView([
      [reconciliationOf('wallet-1', 'Ações EUA'), reconciliationOf('wallet-2', 'Fundos')],
      [reconciliationOf('wallet-2', 'Fundos')],
    ])

    wrapper.findComponent(CashReconciliationCard).vm.$emit('registered', ['Ações EUA: feito'])
    await flushPromises()

    expect(useWalletsStore().refresh).toHaveBeenCalled()
    expect(wrapper.findAllComponents(CashReconciliationCard)).toHaveLength(1)
    expect(wrapper.get('[data-testid="reconciliation-progress"]').text()).toContain(
      '1 de 2 carteiras conciliadas',
    )
  })

  it('ends in the success state listing what was registered, with a link to the overview', async () => {
    const { wrapper } = await mountView([[reconciliationOf('wallet-1', 'Ações EUA')], []])

    wrapper
      .findComponent(CashReconciliationCard)
      .vm.$emit('registered', ['Ações EUA: R$ 500,00 sacados para o banco'])
    await flushPromises()

    const done = wrapper.get('[data-testid="reconciliation-done"]')
    expect(done.text()).toContain('Todo o caixa está conciliado.')
    expect(wrapper.get('[data-testid="reconciliation-registered"]').text()).toBe(
      'Ações EUA: R$ 500,00 sacados para o banco',
    )
    expect(done.get('a').attributes('href')).toBe('/overview')
  })

  it('reloads only the interrupted wallet, keeping what was already registered', async () => {
    const { wrapper } = await mountView([
      [reconciliationOf('wallet-1', 'Ações EUA'), reconciliationOf('wallet-2', 'Fundos')],
      [
        { ...reconciliationOf('wallet-1', 'Ações EUA'), cash: 200 },
        { ...reconciliationOf('wallet-2', 'Fundos'), cash: 999 },
      ],
      [],
    ])

    wrapper.findComponent(CashReconciliationCard).vm.$emit('interrupted', ['Ações EUA: feito'])
    await flushPromises()

    const cashes = wrapper.findAll('[data-testid="reconciliation-cash"]').map((cash) => cash.text())
    expect(cashes).toEqual(['R$ 200,00', 'R$ 500,00'])
    expect(useWalletsStore().refresh).toHaveBeenCalled()

    wrapper.findComponent(CashReconciliationCard).vm.$emit('registered', ['Ações EUA: resto'])
    await flushPromises()

    expect(wrapper.get('[data-testid="reconciliation-registered"]').text()).toBe(
      'Ações EUA: feitoAções EUA: resto',
    )
  })

  it('keeps the card of an interrupted wallet whose cash is all gone', async () => {
    const { wrapper } = await mountView([[reconciliationOf('wallet-1', 'Ações EUA')], []])

    wrapper.findComponent(CashReconciliationCard).vm.$emit('interrupted', [])
    await flushPromises()

    expect(wrapper.get('[data-testid="reconciliation-cash"]').text()).toBe('R$ 0,00')
    expect(wrapper.find('[data-testid="reconciliation-done"]').exists()).toBe(false)
  })

  it('counts what was already registered when the reload after a failure also fails', async () => {
    const { wrapper } = await mountView([
      [{ ...reconciliationOf('wallet-1', 'Ações EUA'), cash: 1000 }],
    ])
    vi.mocked(cashApi.findReconciliation).mockRejectedValue(new Error('network'))
    vi.mocked(cashApi.withdrawToBank)
      .mockResolvedValueOnce()
      .mockRejectedValueOnce({ isAxiosError: true, response: { status: 500, data: {} } })
      .mockResolvedValue()

    await toBankLine(wrapper, 0, '600')
    await wrapper.get('[data-testid="reconciliation-add-line"]').trigger('click')
    await toBankLine(wrapper, 1, '300')
    await wrapper.get('[data-testid="reconciliation-submit"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="reconciliation-cash"]').text()).toBe('R$ 400,00')
    expect(wrapper.get('[data-testid="reconciliation-remaining"]').text()).toContain('R$ 100,00')

    await wrapper.get('[data-testid="reconciliation-submit"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="reconciliation-registered"]').text()).toContain(
      'R$ 100,00 continuam em caixa',
    )
  })

  it('does not send an unanswered line again before the cash has been reloaded', async () => {
    const { wrapper } = await mountView([
      [{ ...reconciliationOf('wallet-1', 'Ações EUA'), cash: 1000 }],
    ])
    vi.mocked(cashApi.findReconciliation).mockRejectedValue(new Error('network'))
    vi.mocked(cashApi.withdrawToBank)
      .mockResolvedValueOnce()
      .mockRejectedValueOnce({ isAxiosError: true })

    await toBankLine(wrapper, 0, '600')
    await wrapper.get('[data-testid="reconciliation-add-line"]').trigger('click')
    await toBankLine(wrapper, 1, '300')
    await wrapper.get('[data-testid="reconciliation-submit"]').trigger('click')
    await flushPromises()

    const error = () => wrapper.get('[data-testid="reconciliation-error"]').text()
    const submitButton = () => wrapper.get('[data-testid="reconciliation-submit"]')
    expect(error()).toContain('Não foi possível confirmar se o registro foi feito.')
    expect(error()).not.toContain('Não foi possível registrar a conciliação.')
    expect(submitButton().attributes('disabled')).toBeDefined()
    await submitButton().trigger('click')
    await wrapper.get('[data-testid="reconciliation-reload"]').trigger('click')
    await flushPromises()
    expect(submitButton().attributes('disabled')).toBeDefined()
    expect(cashApi.withdrawToBank).toHaveBeenCalledTimes(2)

    vi.mocked(cashApi.findReconciliation).mockResolvedValue([
      { ...reconciliationOf('wallet-1', 'Ações EUA'), cash: 400 },
    ])
    await wrapper.get('[data-testid="reconciliation-reload"]').trigger('click')
    await flushPromises()

    expect(submitButton().attributes('disabled')).toBeUndefined()
    expect(error()).toContain('Confira o caixa da carteira antes de tentar novamente.')
    expect(wrapper.find('[data-testid="reconciliation-reload"]').exists()).toBe(false)
  })

  it('drops the card of a registered wallet even when the reload fails', async () => {
    const { wrapper } = await mountView([[reconciliationOf('wallet-1', 'Ações EUA')]])
    vi.mocked(cashApi.findReconciliation).mockRejectedValue(new Error('network'))

    wrapper.findComponent(CashReconciliationCard).vm.$emit('registered', ['Ações EUA: feito'])
    await flushPromises()

    expect(wrapper.findAllComponents(CashReconciliationCard)).toHaveLength(0)
    expect(wrapper.get('[data-testid="reconciliation-registered"]').text()).toBe('Ações EUA: feito')
  })

  it('shows the success state without a progress card when nothing was pending', async () => {
    const { wrapper } = await mountView([[]])

    expect(wrapper.find('[data-testid="reconciliation-progress"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="reconciliation-registered"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="reconciliation-done"]').exists()).toBe(true)
  })

  it('goes back to the wallets', async () => {
    const { wrapper, router } = await mountView([[]])

    await wrapper
      .findAll('button')
      .find((button) => button.text() === 'Carteiras')!
      .trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('wallets')
  })
})
