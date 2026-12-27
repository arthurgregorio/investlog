import { describe, expect, it, vi, beforeEach, afterEach } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import AddInvestmentModal from './AddInvestmentModal.vue'
import { holdingsApi } from '@/api/holdings'
import { useWalletsStore } from '@/stores/wallets'
import { useTypesListStore } from '@/stores/typesList'
import { useHoldingsListStore } from '@/stores/holdingsList'
import { useTypeLabelsStore } from '@/stores/typeLabels'
import type { WalletKind, WalletResponse } from '@/types'

vi.mock('@/api/holdings', () => ({
  holdingsApi: {
    createStockHolding: vi.fn(),
    createCryptoHolding: vi.fn(),
    createFundHolding: vi.fn(),
    getIssuers: vi.fn().mockResolvedValue([]),
  },
}))

let activeWrapper: VueWrapper | undefined

function wallet(id: string, kind: WalletKind): WalletResponse {
  return {
    id,
    name: `Carteira ${id}`,
    kind,
    currency: 'BRL',
    holdingCount: 0,
    totalInvested: 0,
    currentValue: null,
    gain: null,
    gainPct: null,
    cash: 0,
    cashReconciled: true,
    createdAt: '2026-01-01T00:00:00Z',
  }
}

function mountModal(
  options: { initialKind?: WalletKind; initialWalletId?: string; wallets?: WalletResponse[] } = {},
) {
  const pinia = createTestingPinia({
    initialState: {
      wallets: { wallets: options.wallets ?? [wallet('stocks-1', 'STOCKS')] },
      typesList: {
        holdingTypes: [
          { id: 'stock-type-1', name: 'Ação', kinds: ['STOCKS'], usageCount: 0 },
          { id: 'fund-type-1', name: 'Renda Fixa', kinds: ['FUNDS'], usageCount: 0 },
        ],
      },
    },
  })
  activeWrapper = mount(AddInvestmentModal, {
    props: { initialKind: options.initialKind, initialWalletId: options.initialWalletId },
    global: { plugins: [pinia] },
    attachTo: document.body,
  })
  return activeWrapper
}

function buttonLabelled(wrapper: VueWrapper, label: string) {
  return wrapper.findAll('button').find((button) => button.text().includes(label))!
}

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

describe('AddInvestmentModal', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('loads the wallets and the asset types when it opens', () => {
    mountModal()

    expect(useWalletsStore().load).toHaveBeenCalled()
    expect(useTypesListStore().load).toHaveBeenCalled()
  })

  it('keeps Adicionar disabled until the form is valid', async () => {
    const wrapper = mountModal()

    expect(buttonLabelled(wrapper, 'Adicionar').attributes('disabled')).toBeDefined()

    await wrapper.find('input[placeholder="PETR4"]').setValue('petr4')
    const [quantityInput, priceInput] = wrapper.findAll('input[inputmode]:not([inputmode="none"])')
    await quantityInput.setValue('10')
    await priceInput.setValue('36,50')

    expect(buttonLabelled(wrapper, 'Adicionar').attributes('disabled')).toBeUndefined()
  })

  it('submits a stock, refreshes the holdings list and closes', async () => {
    vi.mocked(holdingsApi.createStockHolding).mockResolvedValue({} as never)
    const wrapper = mountModal()

    await wrapper.find('input[placeholder="PETR4"]').setValue('petr4')
    const [quantityInput, priceInput] = wrapper.findAll('input[inputmode]:not([inputmode="none"])')
    await quantityInput.setValue('10')
    await priceInput.setValue('36,50')
    await buttonLabelled(wrapper, 'Adicionar').trigger('click')
    await flushPromises()

    expect(holdingsApi.createStockHolding).toHaveBeenCalledWith(
      'stocks-1',
      expect.objectContaining({
        typeId: 'stock-type-1',
        ticker: 'PETR4',
        lot: expect.objectContaining({ quantity: 10, price: 36.5 }),
      }),
    )
    expect(useHoldingsListStore().invalidate).toHaveBeenCalled()
    expect(useTypeLabelsStore().invalidate).toHaveBeenCalled()
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('opens on the given wallet and submits into it', async () => {
    vi.mocked(holdingsApi.createStockHolding).mockResolvedValue({} as never)
    const wrapper = mountModal({
      initialKind: 'STOCKS',
      initialWalletId: 'stocks-2',
      wallets: [wallet('stocks-1', 'STOCKS'), wallet('stocks-2', 'STOCKS')],
    })

    expect(wrapper.get<HTMLSelectElement>('select').element.value).toBe('stocks-2')

    await wrapper.find('input[placeholder="PETR4"]').setValue('itub4')
    const [quantityInput, priceInput] = wrapper.findAll('input[inputmode]:not([inputmode="none"])')
    await quantityInput.setValue('5')
    await priceInput.setValue('30,00')
    await buttonLabelled(wrapper, 'Adicionar').trigger('click')
    await flushPromises()

    expect(holdingsApi.createStockHolding).toHaveBeenCalledWith(
      'stocks-2',
      expect.objectContaining({ ticker: 'ITUB4' }),
    )
  })

  it('submits a fund contribution when opened on the funds kind', async () => {
    vi.mocked(holdingsApi.createFundHolding).mockResolvedValue({} as never)
    const wrapper = mountModal({
      initialKind: 'FUNDS',
      wallets: [wallet('funds-1', 'FUNDS')],
    })

    await wrapper.find('input[placeholder="ex.: Tesouro Selic 2029"]').setValue('Tesouro Selic')
    await wrapper.findAll('input[inputmode]:not([inputmode="none"])')[2].setValue('1500,00')
    await buttonLabelled(wrapper, 'Adicionar').trigger('click')
    await flushPromises()

    expect(holdingsApi.createFundHolding).toHaveBeenCalledWith(
      'funds-1',
      expect.objectContaining({
        typeId: 'fund-type-1',
        name: 'Tesouro Selic',
        contribution: expect.objectContaining({ amount: 1500 }),
      }),
    )
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('sends the issuer, liquidity and FGC coverage of a fund when they are filled', async () => {
    vi.mocked(holdingsApi.createFundHolding).mockResolvedValue({} as never)
    const wrapper = mountModal({
      initialKind: 'FUNDS',
      wallets: [wallet('funds-1', 'FUNDS')],
    })

    await wrapper.find('input[placeholder="ex.: Tesouro Selic 2029"]').setValue('CDB')
    await wrapper.findAll('input[inputmode]:not([inputmode="none"])')[2].setValue('1500,00')
    await wrapper.find('input[placeholder="ex.: Banco Aurora"]').setValue('  Banco Aurora ')
    await wrapper.find('select[data-testid="liquidity-select"]').setValue('AT_MATURITY')
    await wrapper.find('select[data-testid="fgc-coverage-select"]').setValue('COVERED')
    await buttonLabelled(wrapper, 'Adicionar').trigger('click')
    await flushPromises()

    expect(holdingsApi.createFundHolding).toHaveBeenCalledWith(
      'funds-1',
      expect.objectContaining({
        issuer: 'Banco Aurora',
        liquidity: 'AT_MATURITY',
        fgcCoverage: 'COVERED',
      }),
    )
  })

  it('forwards the create-wallet request of the form when no wallet fits the kind', async () => {
    const wrapper = mountModal({ initialKind: 'CRYPTO' })

    expect(document.body.textContent).toContain('Nenhuma carteira de cripto ainda.')
    await buttonLabelled(wrapper, 'Criar carteira').trigger('click')

    expect(wrapper.emitted('create-wallet')).toEqual([['CRYPTO']])
  })

  it('closes without submitting when cancelled', async () => {
    const wrapper = mountModal()

    await buttonLabelled(wrapper, 'Cancelar').trigger('click')

    expect(wrapper.emitted('close')).toHaveLength(1)
    expect(holdingsApi.createStockHolding).not.toHaveBeenCalled()
    expect(useHoldingsListStore().invalidate).not.toHaveBeenCalled()
  })
})
