import { afterEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import CashReconciliationCard from './CashReconciliationCard.vue'
import { cashApi } from '@/api/cash'
import { useRatesStore } from '@/stores/rates'
import { useWalletsStore } from '@/stores/wallets'
import { toIsoDate } from '@/utils/isoDate'
import type { CashReconciliation, WalletResponse } from '@/types'
import { walletResponse } from '@/test/walletResponseFixture'

vi.mock('@/api/cash', () => ({
  cashApi: { transfer: vi.fn(), withdrawToBank: vi.fn(), markReconciled: vi.fn() },
}))

function walletOf(id: string, name: string, currency: string): WalletResponse {
  return walletResponse({ id, name, currency, holdingCount: 1 })
}

function reconciliationOf(overrides: Partial<CashReconciliation> = {}): CashReconciliation {
  return {
    walletId: 'wallet-us',
    walletName: 'Ações EUA',
    kind: 'STOCKS',
    currency: 'USD',
    cash: 1000,
    sources: [
      {
        resultId: 'result-2',
        date: '2026-10-06',
        holdingName: 'Nvidia',
        ticker: 'NVDA',
        amount: 420,
        type: 'WITHDRAWAL',
        incomeType: null,
      },
      {
        resultId: 'result-1',
        date: '2026-09-15',
        holdingName: 'Apple',
        ticker: null,
        amount: 580,
        type: 'WITHDRAWAL',
        incomeType: null,
      },
    ],
    suggestion: {
      walletId: 'wallet-br',
      walletName: 'Ações Brasil',
      walletCurrency: 'BRL',
      holdingName: 'Petrobras',
      ticker: 'PETR4',
      purchaseDate: '2026-09-20',
      newMoney: 2660,
      rate: 5.32,
    },
    ...overrides,
  }
}

let activeWrapper: VueWrapper | undefined

function mountCard(reconciliation = reconciliationOf()) {
  const pinia = createTestingPinia()
  useWalletsStore().wallets = [
    walletOf('wallet-us', 'Ações EUA', 'USD'),
    walletOf('wallet-br', 'Ações Brasil', 'BRL'),
    walletOf('wallet-reserve', 'Reserva', 'USD'),
  ]
  useRatesStore().rates = [
    { currencyCode: 'BRL', rate: 1 },
    { currencyCode: 'USD', rate: 5.4 },
  ]
  activeWrapper = mount(CashReconciliationCard, {
    props: { reconciliation },
    global: { plugins: [pinia] },
    attachTo: document.body,
  })
  return activeWrapper
}

type Scope = Pick<ReturnType<VueWrapper['get']>, 'get'>

function sourceOf(wrapper: VueWrapper, label: string) {
  return wrapper
    .findAll('[data-testid="reconciliation-source"]')
    .find((source) => source.text().includes(label))!
}

function destinationLine(wrapper: VueWrapper, title: string) {
  return wrapper
    .findAll('[data-testid="reconciliation-line"]')
    .find((line) => line.get('[data-testid="reconciliation-line-title"]').text() === title)!
}

function inputOf(scope: Scope, testId: string) {
  const element = scope.get(`[data-testid="${testId}"]`)
  const tag = element.element.tagName
  return tag === 'INPUT' || tag === 'SELECT' ? element : element.get('input, select')
}

async function chooseDestination(wrapper: VueWrapper, label: string, title?: string) {
  const line = title
    ? destinationLine(wrapper, title)
    : wrapper.get('[data-testid="reconciliation-line"]')
  await line
    .findAll('button')
    .find((button) => button.text() === label)!
    .trigger('click')
}

function submitButton(wrapper: VueWrapper) {
  return wrapper.get('[data-testid="reconciliation-submit"]')
}

async function submit(wrapper: VueWrapper) {
  await submitButton(wrapper).trigger('click')
  await flushPromises()
}

afterEach(() => {
  activeWrapper?.unmount()
  activeWrapper = undefined
  vi.clearAllMocks()
})

describe('CashReconciliationCard', () => {
  it('says whether each source is a redemption or which kind of payment', () => {
    const [withdrawal] = reconciliationOf().sources
    const wrapper = mountCard(
      reconciliationOf({
        sources: [
          withdrawal!,
          { ...withdrawal!, resultId: 'income-1', type: 'INCOME', incomeType: 'DIVIDEND' },
        ],
      }),
    )

    expect(wrapper.text()).toContain('Resgates e proventos que formaram este caixa')
    expect(sourceOf(wrapper, 'Resgate').text()).toContain('Resgate · 06/10/2026')
    const payment = sourceOf(wrapper, 'Dividendo')
    expect(payment.text()).toContain('Dividendo · 06/10/2026')
    expect(payment.find('.mdi-hand-coin-outline').exists()).toBe(true)
  })

  it('shows the wallet, its cash and the exits that formed it', () => {
    const wrapper = mountCard()

    expect(wrapper.text()).toContain('Ações EUA')
    expect(wrapper.get('[data-testid="reconciliation-cash"]').text()).toBe('US$ 1.000,00')
    expect(
      wrapper.findAll('[data-testid="reconciliation-source"]').map((source) => source.text()),
    ).toEqual(['NVDAResgate · 06/10/2026US$ 420,00', 'AppleResgate · 15/09/2026US$ 580,00'])
  })

  it('describes the suggestion and fills the first line from it', async () => {
    vi.mocked(cashApi.transfer).mockResolvedValue()
    vi.mocked(cashApi.markReconciled).mockResolvedValue()
    const wrapper = mountCard()

    expect(wrapper.get('[data-testid="reconciliation-suggestion"]').text()).toContain('PETR4')
    await wrapper.get('[data-testid="reconciliation-use-suggestion"]').trigger('click')

    expect((inputOf(wrapper, 'reconciliation-amount').element as HTMLInputElement).value).toBe(
      '500,00',
    )
    expect((inputOf(wrapper, 'reconciliation-rate').element as HTMLInputElement).value).toBe('5,32')
    await submit(wrapper)

    expect(cashApi.transfer).toHaveBeenCalledWith('wallet-us', {
      destinationWalletId: 'wallet-br',
      transferDate: '2026-09-20',
      amount: 500,
      rate: 5.32,
    })
  })

  it('caps the suggested amount at the cash', async () => {
    const wrapper = mountCard(
      reconciliationOf({
        cash: 300,
        suggestion: { ...reconciliationOf().suggestion!, newMoney: 5320 },
      }),
    )

    await wrapper.get('[data-testid="reconciliation-use-suggestion"]').trigger('click')

    expect((inputOf(wrapper, 'reconciliation-amount').element as HTMLInputElement).value).toBe(
      '300,00',
    )
  })

  it('names a suggested holding without a ticker by its name', () => {
    const wrapper = mountCard(
      reconciliationOf({ suggestion: { ...reconciliationOf().suggestion!, ticker: null } }),
    )

    expect(wrapper.get('[data-testid="reconciliation-suggestion"]').text()).toContain('Petrobras')
  })

  it('dates a line today when the wallet lists no exits', async () => {
    vi.mocked(cashApi.withdrawToBank).mockResolvedValue()
    vi.mocked(cashApi.markReconciled).mockResolvedValue()
    const wrapper = mountCard(reconciliationOf({ sources: [] }))

    await chooseDestination(wrapper, 'Banco')
    await inputOf(wrapper, 'reconciliation-amount').setValue('100,00')
    await submit(wrapper)

    expect(vi.mocked(cashApi.withdrawToBank).mock.calls[0]![1].withdrawalDate).toBe(
      toIsoDate(new Date()),
    )
  })

  it('names each destination wallet with its kind and currency', () => {
    const wrapper = mountCard()

    expect(
      wrapper
        .get('[data-testid="reconciliation-destination"]')
        .findAll('option[value]')
        .map((option) => option.text()),
    ).toEqual(['Ações Brasil · Ações · BRL', 'Reserva · Ações · USD'])
  })

  it('shows no suggestion when the server found none', () => {
    const wrapper = mountCard(reconciliationOf({ suggestion: null }))

    expect(wrapper.find('[data-testid="reconciliation-suggestion"]').exists()).toBe(false)
  })

  it('prefills a transfer at the current rate on the first exit date, and sends no rate in the same currency', async () => {
    vi.mocked(cashApi.transfer).mockResolvedValue()
    vi.mocked(cashApi.markReconciled).mockResolvedValue()
    const wrapper = mountCard()

    await inputOf(wrapper, 'reconciliation-destination').setValue('wallet-br')
    expect((inputOf(wrapper, 'reconciliation-rate').element as HTMLInputElement).value).toBe('5,4')

    await inputOf(wrapper, 'reconciliation-destination').setValue('wallet-reserve')
    const sameCurrencyRate = inputOf(wrapper, 'reconciliation-rate')
    expect((sameCurrencyRate.element as HTMLInputElement).value).toBe('1')
    expect(sameCurrencyRate.attributes('disabled')).toBeDefined()
    await inputOf(wrapper, 'reconciliation-amount').setValue('1000,00')
    await submit(wrapper)

    expect(cashApi.transfer).toHaveBeenCalledWith('wallet-us', {
      destinationWalletId: 'wallet-reserve',
      transferDate: '2026-09-15',
      amount: 1000,
    })
    expect(cashApi.markReconciled).toHaveBeenCalledWith('wallet-us')
    expect(wrapper.emitted('registered')![0]).toEqual([
      ['Ações EUA: US$ 1.000,00 transferidos para Reserva'],
    ])
  })

  it('splits the cash between a bank withdrawal and what stays in cash', async () => {
    vi.mocked(cashApi.withdrawToBank).mockResolvedValue()
    vi.mocked(cashApi.markReconciled).mockResolvedValue()
    const wrapper = mountCard()

    await chooseDestination(wrapper, 'Banco')
    await inputOf(wrapper, 'reconciliation-bank').setValue(' Itaú ')
    await inputOf(wrapper, 'reconciliation-amount').setValue('600,00')
    await wrapper.get('[data-testid="reconciliation-add-line"]').trigger('click')
    await chooseDestination(wrapper, 'Continua em caixa', 'Destino 2')

    expect(wrapper.get('[data-testid="reconciliation-remaining"]').text()).toBe(
      'Fica em caixa: US$ 400,00',
    )
    await submit(wrapper)

    expect(cashApi.withdrawToBank).toHaveBeenCalledWith('wallet-us', {
      withdrawalDate: '2026-09-15',
      amount: 600,
      bankName: 'Itaú',
    })
    expect(wrapper.emitted('registered')![0]).toEqual([
      ['Ações EUA: US$ 600,00 sacados para Itaú', 'Ações EUA: US$ 400,00 continuam em caixa'],
    ])
  })

  it('withdraws to an unnamed bank with the exchange rate locked at one', async () => {
    vi.mocked(cashApi.withdrawToBank).mockResolvedValue()
    vi.mocked(cashApi.markReconciled).mockResolvedValue()
    const wrapper = mountCard()

    await chooseDestination(wrapper, 'Banco')
    expect(inputOf(wrapper, 'reconciliation-rate').attributes('disabled')).toBeDefined()
    await inputOf(wrapper, 'reconciliation-amount').setValue('1000,00')
    await submit(wrapper)

    expect(vi.mocked(cashApi.withdrawToBank).mock.calls[0]![1]).toEqual({
      withdrawalDate: '2026-09-15',
      amount: 1000,
    })
    expect(wrapper.emitted('registered')![0]).toEqual([
      ['Ações EUA: US$ 1.000,00 sacados para o banco'],
    ])
  })

  it('only marks the wallet reconciled when everything stays in cash', async () => {
    vi.mocked(cashApi.markReconciled).mockResolvedValue()
    const wrapper = mountCard()

    await chooseDestination(wrapper, 'Continua em caixa')
    await submit(wrapper)

    expect(cashApi.transfer).not.toHaveBeenCalled()
    expect(cashApi.withdrawToBank).not.toHaveBeenCalled()
    expect(cashApi.markReconciled).toHaveBeenCalledWith('wallet-us')
  })

  it('numbers the destinations once there are several, blocks a split that exceeds the cash and removes an extra line', async () => {
    const wrapper = mountCard()
    expect(wrapper.find('[data-testid="reconciliation-line-title"]').exists()).toBe(false)

    await chooseDestination(wrapper, 'Banco')
    await inputOf(wrapper, 'reconciliation-amount').setValue('800,00')
    await wrapper.get('[data-testid="reconciliation-add-line"]').trigger('click')
    expect(
      wrapper.findAll('[data-testid="reconciliation-line-title"]').map((title) => title.text()),
    ).toEqual(['Destino 1', 'Destino 2'])
    await chooseDestination(wrapper, 'Banco', 'Destino 2')
    await inputOf(destinationLine(wrapper, 'Destino 2'), 'reconciliation-amount').setValue('300,00')

    expect(wrapper.get('[data-testid="reconciliation-remaining"]').text()).toBe(
      'Excede o caixa em US$ 100,00',
    )
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await wrapper.get('[data-testid="reconciliation-remove-line"]').trigger('click')

    expect(wrapper.findAll('[data-testid="reconciliation-line"]')).toHaveLength(1)
    expect(submitButton(wrapper).attributes('disabled')).toBeUndefined()
  })

  it('keeps "Registrar" disabled until a transfer has a destination and an amount', async () => {
    const wrapper = mountCard()
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await inputOf(wrapper, 'reconciliation-amount').setValue('100,00')
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await inputOf(wrapper, 'reconciliation-destination').setValue('wallet-br')
    await inputOf(wrapper, 'reconciliation-rate').setValue('')
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()
  })

  it('shows a server refusal inline and emits nothing', async () => {
    vi.mocked(cashApi.withdrawToBank).mockRejectedValue({
      isAxiosError: true,
      response: { status: 400, data: { detail: 'Caixa insuficiente' } },
    })
    const wrapper = mountCard()

    await chooseDestination(wrapper, 'Banco')
    await inputOf(wrapper, 'reconciliation-amount').setValue('100,00')
    await submit(wrapper)

    expect(wrapper.get('[data-testid="reconciliation-error"]').text()).toBe('Caixa insuficiente')
    expect(wrapper.emitted('registered')).toBeUndefined()
  })

  it('counts the amount that was sent when the line is edited while it is being registered', async () => {
    let confirm!: () => void
    vi.mocked(cashApi.withdrawToBank)
      .mockReturnValueOnce(new Promise<void>((resolve) => (confirm = resolve)))
      .mockRejectedValueOnce(new Error('refused'))
    const wrapper = mountCard()
    await fillTwoBankLines(wrapper)

    await submit(wrapper)
    await inputOf(destinationLine(wrapper, 'Destino 1'), 'reconciliation-amount').setValue('100,00')
    confirm()
    await flushPromises()

    expect(wrapper.emitted('interrupted')![0]).toEqual([
      ['Ações EUA: US$ 600,00 sacados para o banco'],
      600,
      false,
    ])
  })

  async function fillTwoBankLines(wrapper: VueWrapper) {
    await chooseDestination(wrapper, 'Banco')
    await inputOf(wrapper, 'reconciliation-amount').setValue('600,00')
    await wrapper.get('[data-testid="reconciliation-add-line"]').trigger('click')
    await chooseDestination(wrapper, 'Banco', 'Destino 2')
    await inputOf(destinationLine(wrapper, 'Destino 2'), 'reconciliation-amount').setValue('300,00')
  }

  it('sends only the lines still unregistered when a failed reconciliation is retried', async () => {
    vi.mocked(cashApi.withdrawToBank)
      .mockResolvedValueOnce()
      .mockRejectedValueOnce(new Error('network'))
      .mockResolvedValueOnce()
    vi.mocked(cashApi.markReconciled).mockResolvedValue()
    const wrapper = mountCard()
    await fillTwoBankLines(wrapper)

    await submit(wrapper)

    expect(wrapper.findAll('[data-testid="reconciliation-line"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="reconciliation-error"]').text()).toContain(
      '1 destino já foi registrado',
    )
    expect(wrapper.emitted('interrupted')).toEqual([
      [['Ações EUA: US$ 600,00 sacados para o banco'], 600, false],
    ])
    expect(wrapper.emitted('registered')).toBeUndefined()

    await wrapper.setProps({ reconciliation: reconciliationOf({ cash: 400 }) })
    await submit(wrapper)

    expect(vi.mocked(cashApi.withdrawToBank).mock.calls.map((call) => call[1].amount)).toEqual([
      600, 300, 300,
    ])
    expect(wrapper.emitted('registered')).toEqual([
      [['Ações EUA: US$ 300,00 sacados para o banco', 'Ações EUA: US$ 100,00 continuam em caixa']],
    ])
  })

  it('only marks the wallet on the retry when every line was already registered', async () => {
    vi.mocked(cashApi.withdrawToBank).mockResolvedValue()
    vi.mocked(cashApi.markReconciled)
      .mockRejectedValueOnce(new Error('network'))
      .mockResolvedValueOnce()
    const wrapper = mountCard()
    await fillTwoBankLines(wrapper)

    await submit(wrapper)

    expect(wrapper.get('[data-testid="reconciliation-error"]').text()).toContain(
      '2 destinos já foram registrados',
    )
    await submit(wrapper)

    expect(cashApi.withdrawToBank).toHaveBeenCalledTimes(2)
    expect(cashApi.markReconciled).toHaveBeenCalledTimes(2)
    expect(wrapper.emitted('registered')).toHaveLength(1)
  })

  it('falls back to a generic message when the refusal has no detail', async () => {
    vi.mocked(cashApi.markReconciled).mockRejectedValue(new Error('network'))
    const wrapper = mountCard()

    await chooseDestination(wrapper, 'Continua em caixa')
    await submit(wrapper)

    expect(wrapper.get('[data-testid="reconciliation-error"]').text()).toBe(
      'Não foi possível registrar a conciliação.',
    )
  })
})
