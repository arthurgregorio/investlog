import { describe, expect, it, beforeEach, afterEach, vi } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia, type TestingPinia } from '@pinia/testing'
import { reactive } from 'vue'
import AddInvestmentForm from './AddInvestmentForm.vue'
import type { AddInvestmentForm as AddInvestmentFormState } from '@/composables/useAddInvestmentForm'
import type { WalletKind, WalletResponse } from '@/types'
import { defaultStrategy, strategy } from '@/test/strategyFixtures'
import { walletResponse } from '@/test/walletResponseFixture'
import { fieldByLabel } from '@/test/queries'

vi.mock('@/api/holdings', () => ({
  holdingsApi: { getIssuers: vi.fn().mockResolvedValue([]) },
}))

function wallet(overrides: Partial<WalletResponse> = {}): WalletResponse {
  return walletResponse({ name: 'Corretora', createdAt: '2024-01-01', ...overrides })
}

function buildForm(overrides: Partial<AddInvestmentFormState> = {}): AddInvestmentFormState {
  return reactive({
    kind: 'STOCKS',
    walletId: 'wallet-1',
    typeId: '',
    segmentId: '',
    strategyId: 'strategy-long',
    strategyClassId: 'class-brazil',
    ticker: '',
    name: '',
    date: new Date(),
    quantity: '',
    price: '',
    currentPrice: '',
    amount: '',
    currentValue: '',
    administrationFeeRate: '',
    performanceFeeRate: '',
    maturityDate: null,
    issuer: '',
    liquidity: '',
    fgcCoverage: '',
    submitting: false,
    walletsOfKind: [wallet()],
    valid: true,
    ...overrides,
  }) as AddInvestmentFormState
}

let activeWrapper: VueWrapper | undefined
let pinia: TestingPinia

function mountForm(form: AddInvestmentFormState) {
  activeWrapper = mount(AddInvestmentForm, {
    props: { form },
    global: { plugins: [pinia] },
    attachTo: document.body,
  })
  return activeWrapper
}

function labelsOf(wrapper: VueWrapper) {
  return wrapper
    .findAll('label')
    .filter((label) => !label.find('input').exists())
    .map((label) => {
      const tooltip = label.find('.tooltip-content')
      return tooltip.exists() ? label.text().replace(tooltip.text(), '').trim() : label.text()
    })
}

function inputStartingWith(wrapper: VueWrapper, text: string) {
  const label = wrapper.findAll('label').find((candidate) => candidate.text().startsWith(text))!
  return wrapper.get<HTMLInputElement>(`[id="${label.attributes('for')}"]`)
}

function tooltipsOf(wrapper: VueWrapper) {
  return wrapper.findAll('label .tooltip-content').map((tooltip) => tooltip.text())
}

describe('AddInvestmentForm', () => {
  beforeEach(() => {
    pinia = createTestingPinia({
      initialState: {
        strategies: { strategies: [strategy(), defaultStrategy()] },
        typesList: {
          holdingTypes: [
            { id: 'stock-type-1', name: 'Ação', kinds: ['STOCKS'], usageCount: 0 },
            { id: 'stock-type-2', name: 'FII', kinds: ['STOCKS'], usageCount: 0 },
            { id: 'fund-type-1', name: 'Renda Fixa', kinds: ['FUNDS'], usageCount: 0 },
            { id: 'fund-type-2', name: 'Multimercado', kinds: ['FUNDS'], usageCount: 0 },
            { id: 'crypto-type-1', name: 'Moeda', kinds: ['CRYPTO'], usageCount: 0 },
            { id: 'crypto-type-2', name: 'Token', kinds: ['CRYPTO'], usageCount: 0 },
          ],
          segments: [
            { id: 'segment-1', name: 'Energia', usageCount: 0 },
            { id: 'segment-2', name: 'Tecnologia', usageCount: 0 },
          ],
        },
      },
    })
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it.each<[WalletKind, string]>([
    ['STOCKS', 'Petrobras'],
    ['CRYPTO', 'Bitcoin'],
    ['FUNDS', 'ex.: Tesouro Selic 2029'],
  ])('limits the name of a %s holding to 100 characters', (kind, placeholder) => {
    const wrapper = mountForm(buildForm({ kind }))

    expect(wrapper.get(`input[placeholder="${placeholder}"]`).attributes('maxlength')).toBe('100')
    expect(wrapper.find('.help.counter').exists()).toBe(false)
  })

  describe('ticker input', () => {
    it('uppercases and strips non-alphanumeric characters as the user types', async () => {
      const form = buildForm()
      const wrapper = mountForm(form)

      await wrapper.find('input[placeholder="PETR4"]').setValue('petr-4 ab')

      expect(form.ticker).toBe('PETR4AB')
    })
  })

  describe('stocks', () => {
    it('shows the stock type selector with the available types and the quantity and price fields', () => {
      const wrapper = mountForm(buildForm({ kind: 'STOCKS' }))

      expect(labelsOf(wrapper)).toEqual([
        'Tipo de investimento',
        'Carteira',
        'Tipo',
        'Segmento (opcional)',
        'Ticker',
        'Nome (opcional)',
        'Data da aquisição',
        'Quantidade',
        'Preço na aquisição',
        'Preço atual (opcional)',
        'Estratégia',
        'Classe',
      ])
      const optionLabels = wrapper.findAll('option').map((option) => option.text())
      expect(optionLabels).toContain('Ação')
      expect(optionLabels).toContain('FII')
      expect(optionLabels).not.toContain('Renda Fixa')
    })

    it('offers the optional segment, defaulting to none, and writes the choice back', async () => {
      const form = buildForm()
      const wrapper = mountForm(form)

      const segmentSelect = wrapper.find('select[data-testid="segment-select"]')
      expect(segmentSelect.findAll('option').map((option) => option.text())).toEqual([
        'Sem segmento',
        'Energia',
        'Tecnologia',
      ])
      expect((segmentSelect.element as HTMLSelectElement).value).toBe('')

      await segmentSelect.setValue('segment-2')

      expect(form.segmentId).toBe('segment-2')
    })

    it('offers only the stock types and writes the chosen one back', async () => {
      const form = buildForm()
      const wrapper = mountForm(form)

      const typeSelect = wrapper.find('select[data-testid="type-select"]')
      expect(typeSelect.findAll('option').map((option) => option.text())).toEqual(['Ação', 'FII'])

      await typeSelect.setValue('stock-type-2')

      expect(form.typeId).toBe('stock-type-2')
    })

    it('writes the typed quantity, price and current price back to the form as numbers', async () => {
      const form = buildForm()
      const wrapper = mountForm(form)

      const quantityInput = fieldByLabel(wrapper, 'Quantidade')
      const priceInput = fieldByLabel(wrapper, 'Preço na aquisição')
      const currentPriceInput = inputStartingWith(wrapper, 'Preço atual (opcional)')
      await quantityInput.setValue('12,5')
      await priceInput.setValue('36,90')
      await currentPriceInput.setValue('40,00')

      expect(form.quantity).toBe(12.5)
      expect(form.price).toBe(36.9)
      expect(form.currentPrice).toBe(40)
    })

    it('clears a number field back to an empty string when the user erases it', async () => {
      const form = buildForm({ quantity: 5 })
      const wrapper = mountForm(form)

      await fieldByLabel(wrapper, 'Quantidade').setValue('')

      expect(form.quantity).toBe('')
    })

    it('writes the optional name back to the form', async () => {
      const form = buildForm()
      const wrapper = mountForm(form)

      await wrapper.find('input[placeholder="Petrobras"]').setValue('Petrobras PN')

      expect(form.name).toBe('Petrobras PN')
    })

    it('prefixes the price fields with the symbol of the selected wallet currency', () => {
      const wrapper = mountForm(
        buildForm({
          walletId: 'wallet-usd',
          walletsOfKind: [wallet({ id: 'wallet-usd', name: 'Exterior', currency: 'USD' })],
        }),
      )

      expect(
        wrapper.findAll('[data-testid="number-addon"]').map((prefix) => prefix.text()),
      ).toEqual(['US$', 'US$'])
    })

    it('falls back to the BRL symbol when the selected wallet is not in the list', () => {
      const wrapper = mountForm(buildForm({ walletId: 'missing' }))

      expect(
        wrapper.findAll('[data-testid="number-addon"]').map((prefix) => prefix.text()),
      ).toEqual(['R$', 'R$'])
    })
  })

  describe('crypto', () => {
    it('shows the crypto ticker and name placeholders', () => {
      const wrapper = mountForm(buildForm({ kind: 'CRYPTO' }))

      expect(labelsOf(wrapper)).toContain('Sigla / código')
      expect(labelsOf(wrapper)).not.toContain('Ticker')
      expect(wrapper.find('input[placeholder="BTC"]').exists()).toBe(true)
      expect(wrapper.find('input[placeholder="Bitcoin"]').exists()).toBe(true)
      expect(wrapper.findAll('input[inputmode]:not([inputmode="none"])')).toHaveLength(3)
    })

    it('offers an optional type picker with only the crypto types, and a segment picker', async () => {
      const form = buildForm({ kind: 'CRYPTO' })
      const wrapper = mountForm(form)

      expect(labelsOf(wrapper)).toEqual([
        'Tipo de investimento',
        'Carteira',
        'Tipo (opcional)',
        'Segmento (opcional)',
        'Sigla / código',
        'Nome (opcional)',
        'Data da aquisição',
        'Quantidade',
        'Preço na aquisição',
        'Preço atual (opcional)',
        'Estratégia',
        'Classe',
      ])
      const typeSelect = wrapper.find('select[data-testid="type-select"]')
      expect(typeSelect.findAll('option').map((option) => option.text())).toEqual([
        'Sem tipo',
        'Moeda',
        'Token',
      ])
      const segmentSelect = wrapper.find('select[data-testid="segment-select"]')
      expect(segmentSelect.findAll('option').map((option) => option.text())).toEqual([
        'Sem segmento',
        'Energia',
        'Tecnologia',
      ])

      await typeSelect.setValue('crypto-type-2')
      await segmentSelect.setValue('segment-1')

      expect(form.typeId).toBe('crypto-type-2')
      expect(form.segmentId).toBe('segment-1')
    })
  })

  describe('funds', () => {
    it('shows the fund type selector with the amount and current value instead of quantity and price', () => {
      const wrapper = mountForm(buildForm({ kind: 'FUNDS' }))

      expect(labelsOf(wrapper)).toEqual([
        'Tipo de investimento',
        'Carteira',
        'Tipo',
        'Segmento (opcional)',
        'Nome do fundo',
        'Vencimento (opcional)',
        'Emissor (opcional)',
        'Liquidez (opcional)',
        'Cobertura FGC',
        'Taxa de administração (% a.a.)',
        'Taxa de performance (%)',
        'Data do aporte',
        'Valor aportado',
        'Valor atual (opcional)',
        'Estratégia',
        'Classe',
      ])
      const typeSelect = wrapper.find('select[data-testid="type-select"]')
      expect(typeSelect.findAll('option').map((option) => option.text())).toEqual([
        'Renda Fixa',
        'Multimercado',
      ])
      const optionLabels = wrapper.findAll('option').map((option) => option.text())
      expect(optionLabels).not.toContain('FII')
      expect(optionLabels).not.toContain('Moeda')
      expect(wrapper.find('input[placeholder="PETR4"]').exists()).toBe(false)
      expect(wrapper.findAll('input[inputmode]:not([inputmode="none"])')).toHaveLength(4)
    })

    it('shows the two fee rate fields empty and without a currency prefix', () => {
      const wrapper = mountForm(buildForm({ kind: 'FUNDS' }))

      const administrationInput = fieldByLabel(wrapper, 'Taxa de administração (% a.a.)')
      const performanceInput = fieldByLabel(wrapper, 'Taxa de performance (%)')
      expect((administrationInput.element as HTMLInputElement).value).toBe('')
      expect((performanceInput.element as HTMLInputElement).value).toBe('')
      expect(wrapper.findAll('[data-testid="number-addon"]')).toHaveLength(2)
    })

    it('shows the rates already held by the form', () => {
      const wrapper = mountForm(
        buildForm({ kind: 'FUNDS', administrationFeeRate: 1.5, performanceFeeRate: 20 }),
      )

      const administrationInput = fieldByLabel(wrapper, 'Taxa de administração (% a.a.)')
      const performanceInput = fieldByLabel(wrapper, 'Taxa de performance (%)')
      expect((administrationInput.element as HTMLInputElement).value).toBe('1,50')
      expect((performanceInput.element as HTMLInputElement).value).toBe('20,00')
    })

    it('writes the typed fee rates back to the form as numbers', async () => {
      const form = buildForm({ kind: 'FUNDS' })
      const wrapper = mountForm(form)

      const administrationInput = fieldByLabel(wrapper, 'Taxa de administração (% a.a.)')
      const performanceInput = fieldByLabel(wrapper, 'Taxa de performance (%)')
      await administrationInput.setValue('1,50')
      await performanceInput.setValue('0,00')

      expect(form.administrationFeeRate).toBe(1.5)
      expect(form.performanceFeeRate).toBe(0)
    })

    it('clears a fee rate back to an empty string when the user erases it', async () => {
      const form = buildForm({ kind: 'FUNDS', administrationFeeRate: 1.5, performanceFeeRate: 20 })
      const wrapper = mountForm(form)

      const administrationInput = fieldByLabel(wrapper, 'Taxa de administração (% a.a.)')
      const performanceInput = fieldByLabel(wrapper, 'Taxa de performance (%)')
      await administrationInput.setValue('')
      await performanceInput.setValue('')

      expect(form.administrationFeeRate).toBe('')
      expect(form.performanceFeeRate).toBe('')
    })

    it('writes the fund name, amount and current value back to the form', async () => {
      const form = buildForm({ kind: 'FUNDS' })
      const wrapper = mountForm(form)

      await wrapper.find('input[placeholder="ex.: Tesouro Selic 2029"]').setValue('Tesouro Selic')
      const amountInput = fieldByLabel(wrapper, 'Valor aportado')
      const currentValueInput = inputStartingWith(wrapper, 'Valor atual (opcional)')
      await amountInput.setValue('1500,00')
      await currentValueInput.setValue('1520,50')

      expect(form.name).toBe('Tesouro Selic')
      expect(form.amount).toBe(1500)
      expect(form.currentValue).toBe(1520.5)
    })
  })

  describe('kind selector', () => {
    it('switches the form kind when another radio is picked', async () => {
      const form = buildForm()
      const wrapper = mountForm(form)

      const fundsOption = wrapper.findAll('label').find((label) => label.text() === 'Fundos')!
      await fundsOption.get('input[type="radio"]').setValue(true)

      expect(form.kind).toBe('FUNDS')
    })
  })

  describe('wallet selection', () => {
    it('lists the wallets of the kind with their currency', () => {
      const wrapper = mountForm(
        buildForm({
          walletsOfKind: [wallet(), wallet({ id: 'wallet-2', name: 'Exterior', currency: 'USD' })],
        }),
      )

      const optionLabels = wrapper.findAll('option').map((option) => option.text())
      expect(optionLabels).toContain('Corretora · BRL')
      expect(optionLabels).toContain('Exterior · USD')
    })

    it.each<[WalletKind, string]>([
      ['STOCKS', 'ações'],
      ['CRYPTO', 'cripto'],
      ['FUNDS', 'fundos'],
    ])(
      'explains there is no %s wallet and offers to create one, emitting the kind',
      async (kind, label) => {
        const wrapper = mountForm(buildForm({ kind, walletsOfKind: [], walletId: '' }))

        expect(wrapper.text()).toContain(`Nenhuma carteira de ${label} ainda.`)
        expect(wrapper.find('[data-testid="investment-grid"]').exists()).toBe(false)

        await wrapper.find('[data-testid="form-notice"] button').trigger('click')

        expect(wrapper.emitted('create-wallet')).toEqual([[kind]])
      },
    )
  })

  describe('layout and strategy', () => {
    it.each<WalletKind>(['STOCKS', 'CRYPTO', 'FUNDS'])(
      'lays the %s fields out three to a row with the help texts as tooltips',
      (kind) => {
        const wrapper = mountForm(buildForm({ kind }))

        const [thirds, halves] = kind === 'FUNDS' ? [9, 6] : [9, 2]
        const cells = wrapper
          .findAll('[data-testid="investment-grid"] > div')
          .filter((cell) => cell.classes().includes('cell'))
        expect(cells.filter((cell) => cell.classes().includes('is-col-span-2'))).toHaveLength(
          thirds,
        )
        expect(cells.filter((cell) => cell.classes().includes('is-col-span-3'))).toHaveLength(
          halves,
        )
        expect(wrapper.find('.help').exists()).toBe(false)
        expect(tooltipsOf(wrapper)).toEqual([
          ...(kind === 'FUNDS'
            ? [
                'Use o nome do grupo financeiro: o limite do FGC vale para o conglomerado inteiro.',
                'Diária permite resgatar a qualquer momento.',
                'O FGC cobre CDB, LCI e LCA, entre outros. Debêntures, CRI, CRA e letras financeiras ficam de fora.',
              ]
            : []),
          kind === 'FUNDS'
            ? 'Saldo atual do fundo, para calcular o rendimento.'
            : 'Preencha para acompanhar lucro/prejuízo.',
          'Sem escolha, o investimento entra em Sem estratégia · Não definida.',
        ])
      },
    )

    it('offers every strategy and only the classes of the chosen one', async () => {
      const form = buildForm()
      const wrapper = mountForm(form)

      const strategySelect = wrapper.find('select[data-testid="strategy-select"]')
      const classOptions = () =>
        wrapper
          .find('select[data-testid="strategy-class-select"]')
          .findAll('option')
          .map((option) => option.text())

      expect(strategySelect.findAll('option').map((option) => option.text())).toEqual([
        'Longo prazo',
        'Sem estratégia',
      ])
      expect(classOptions()).toEqual(['Ações Brasil', 'Exterior'])

      await strategySelect.setValue('strategy-default')
      expect(form.strategyId).toBe('strategy-default')
      expect(classOptions()).toEqual(['Não definida'])

      await wrapper.find('select[data-testid="strategy-class-select"]').setValue('class-undefined')
      expect(form.strategyClassId).toBe('class-undefined')
    })
  })
})
