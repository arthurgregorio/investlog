import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { AxiosError, AxiosHeaders } from 'axios'
import EditHoldingModal from './EditHoldingModal.vue'
import { holdingsApi } from '@/api/holdings'
import { useTypesListStore } from '@/stores/typesList'
import { useStrategiesStore } from '@/stores/strategies'
import { defaultStrategy, strategy } from '@/test/strategyFixtures'
import type {
  CryptoHoldingDetail,
  FundHoldingDetail,
  HoldingDetail,
  StockHoldingDetail,
  WalletKind,
} from '@/types'

vi.mock('@/api/holdings', () => ({
  holdingsApi: {
    updateHoldingDetails: vi.fn(),
    getIssuers: vi.fn().mockResolvedValue([]),
  },
}))

const history = {
  firstPurchaseDate: null,
  realizedProfit: null,
  movementCount: 0,
}

function stockDetail(overrides: Partial<StockHoldingDetail> = {}): StockHoldingDetail {
  return {
    ...history,
    id: 'holding-1',
    walletId: 'wallet-1',
    typeId: 'stock-type-1',
    typeName: 'Ordinária',
    segmentId: 'segment-1',
    segmentName: 'Energia',
    ticker: 'EGIE3',
    name: 'Engie',
    currentPrice: 42,
    frozen: false,
    incomeTotal: null,
    lastIncomeType: null,
    strategyClassId: 'class-undefined',
    ...overrides,
  }
}

function cryptoDetail(overrides: Partial<CryptoHoldingDetail> = {}): CryptoHoldingDetail {
  return {
    ...history,
    id: 'holding-3',
    walletId: 'wallet-1',
    typeId: null,
    typeName: null,
    segmentId: null,
    segmentName: null,
    ticker: 'BTC',
    name: 'Bitcoin',
    currentPrice: 300000,
    frozen: false,
    strategyClassId: 'class-undefined',
    ...overrides,
  }
}

function fundDetail(overrides: Partial<FundHoldingDetail> = {}): FundHoldingDetail {
  return {
    ...history,
    id: 'holding-2',
    walletId: 'wallet-1',
    typeId: 'fund-type-1',
    typeName: 'Renda fixa',
    segmentId: null,
    segmentName: null,
    name: 'Aurora Capital',
    currentValue: 1000,
    administrationFeeRate: 1.5,
    performanceFeeRate: 20,
    maturityDate: '2029-05-14',
    daysToMaturity: 800,
    frozen: false,
    strategyClassId: 'class-undefined',
    ...overrides,
  }
}

let activeWrapper: VueWrapper | undefined

function mountModal(kind: WalletKind = 'STOCKS', detail: HoldingDetail = stockDetail()) {
  const pinia = createTestingPinia()
  useStrategiesStore(pinia).strategies = [strategy(), defaultStrategy()]
  const typesListStore = useTypesListStore(pinia)
  typesListStore.holdingTypes = [
    { id: 'stock-type-1', name: 'Ordinária', kinds: ['STOCKS'], usageCount: 1 },
    { id: 'stock-type-2', name: 'FII', kinds: ['STOCKS'], usageCount: 1 },
    { id: 'fund-type-1', name: 'Renda fixa', kinds: ['FUNDS'], usageCount: 1 },
    { id: 'crypto-type-1', name: 'Moeda', kinds: ['CRYPTO'], usageCount: 1 },
  ]
  typesListStore.segments = [
    { id: 'segment-1', name: 'Energia', usageCount: 1 },
    { id: 'segment-2', name: 'Tecnologia', usageCount: 0 },
  ]
  activeWrapper = mount(EditHoldingModal, {
    props: { walletId: 'wallet-1', walletName: 'Minha carteira', kind, detail },
    global: { plugins: [pinia], config: { errorHandler: () => undefined } },
    attachTo: document.body,
  })
  return activeWrapper
}

function control(wrapper: VueWrapper, testId: string) {
  const element = wrapper.find(`[data-testid="${testId}"]`)
  return ['INPUT', 'SELECT'].includes(element.element.tagName)
    ? element
    : element.find('input, select')
}

function valueOf(wrapper: VueWrapper, testId: string) {
  return (control(wrapper, testId).element as HTMLInputElement).value
}

function optionTexts(wrapper: VueWrapper, testId: string) {
  return control(wrapper, testId)
    .findAll('option')
    .map((option) => option.text())
}

function labelTexts(wrapper: VueWrapper) {
  return wrapper.findAll('label.label').map((label) => label.text())
}

function submitButton(wrapper: VueWrapper) {
  return wrapper.find('[data-testid="edit-holding-submit"]')
}

async function save(wrapper: VueWrapper) {
  await submitButton(wrapper).trigger('click')
  await flushPromises()
}

function sentDetails() {
  return vi.mocked(holdingsApi.updateHoldingDetails).mock.calls[0][3]
}

function refusal(status: number, data: unknown) {
  const config = { headers: new AxiosHeaders() }
  return new AxiosError('refused', 'ERR_BAD_REQUEST', config, undefined, {
    status,
    statusText: '',
    data,
    headers: {},
    config,
  })
}

describe('EditHoldingModal', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(holdingsApi.updateHoldingDetails).mockResolvedValue(stockDetail())
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('shows a stock with its ticker locked and every registration field preselected', async () => {
    const wrapper = mountModal()
    await flushPromises()

    expect(document.body.textContent).toContain('Editar investimento')
    expect(document.body.textContent).toContain('Dados cadastrais de EGIE3 · Minha carteira.')
    expect(labelTexts(wrapper)).toEqual([
      'Ticker',
      'Nome',
      'Tipo',
      'Segmento',
      'Estratégia',
      'Classe',
    ])
    expect(wrapper.find('input[disabled]').element).toHaveProperty('value', 'EGIE3')
    expect(valueOf(wrapper, 'edit-holding-name')).toBe('Engie')
    expect(valueOf(wrapper, 'edit-holding-type')).toBe('stock-type-1')
    expect(optionTexts(wrapper, 'edit-holding-type')).toEqual(['Ordinária', 'FII'])
    expect(valueOf(wrapper, 'edit-holding-segment')).toBe('segment-1')
    expect(valueOf(wrapper, 'edit-holding-strategy')).toBe('strategy-default')
    expect(valueOf(wrapper, 'edit-holding-class')).toBe('class-undefined')
  })

  it('shows the fund fields, with the maturity date and both fee rates', async () => {
    const wrapper = mountModal('FUNDS', fundDetail())
    await flushPromises()

    expect(labelTexts(wrapper)).toEqual(
      [
        'Nome',
        'Vencimento (opcional)',
        'Tipo',
        'Segmento',
        'Taxa de administração (% a.a.)',
        'Taxa de performance (%)',
        'Emissor (opcional)',
        'Liquidez (opcional)',
        'Cobertura FGC',
        'Estratégia',
        'Classe',
      ].map((label) => expect.stringContaining(label)),
    )
    expect(document.body.textContent).toContain('Dados cadastrais de Aurora Capital')
    expect(valueOf(wrapper, 'edit-holding-maturity')).toBe('14/05/2029')
    expect(valueOf(wrapper, 'edit-holding-administration-fee')).toBe('1,50')
    expect(valueOf(wrapper, 'edit-holding-performance-fee')).toBe('20,00')
    expect(document.body.textContent).toContain('contam como um só ativo')
    expect(document.body.textContent).toContain('lembrete por e-mail')
  })

  it.each<[WalletKind, HoldingDetail]>([
    ['STOCKS', stockDetail()],
    ['CRYPTO', cryptoDetail()],
    ['FUNDS', fundDetail()],
  ])('ties every label of a %s holding to its field', async (kind, detail) => {
    const wrapper = mountModal(kind, detail)
    await flushPromises()

    for (const label of wrapper.findAll('label.label')) {
      const target = document.getElementById(label.attributes('for') ?? '')
      expect(['INPUT', 'SELECT'], label.text()).toContain(target?.tagName)
    }
  })

  it('keeps Salvar disabled until something changes and while the name is blank', async () => {
    const wrapper = mountModal()
    await flushPromises()
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await control(wrapper, 'edit-holding-name').setValue('  Engie  ')
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await control(wrapper, 'edit-holding-name').setValue('   ')
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await control(wrapper, 'edit-holding-name').setValue('Engie Brasil')
    expect(submitButton(wrapper).attributes('disabled')).toBeUndefined()
  })

  it('limits the name to 100 characters without a counter', () => {
    const wrapper = mountModal()

    expect(control(wrapper, 'edit-holding-name').attributes('maxlength')).toBe('100')
    expect(wrapper.find('.help.counter').exists()).toBe(false)
  })

  it('sends every detail of a stock and announces the change', async () => {
    const wrapper = mountModal()
    await flushPromises()

    await control(wrapper, 'edit-holding-name').setValue(' Engie Brasil ')
    await control(wrapper, 'edit-holding-type').setValue('stock-type-2')
    await control(wrapper, 'edit-holding-segment').setValue('')
    await save(wrapper)

    expect(holdingsApi.updateHoldingDetails).toHaveBeenCalledWith(
      'STOCKS',
      'wallet-1',
      'holding-1',
      {
        name: 'Engie Brasil',
        typeId: 'stock-type-2',
        segmentId: null,
        strategyClassId: 'class-undefined',
      },
    )
    expect(document.body.textContent).toContain('Investimento atualizado.')
    expect(wrapper.emitted('updated')).toHaveLength(1)
    expect(wrapper.emitted('close')).toHaveLength(1)
  })

  it('clears the maturity date and the fee rates of a fund', async () => {
    const wrapper = mountModal('FUNDS', fundDetail())
    await flushPromises()

    await wrapper.get('[data-testid="edit-holding-maturity-remove"]').trigger('click')
    await control(wrapper, 'edit-holding-administration-fee').setValue('')
    await control(wrapper, 'edit-holding-performance-fee').setValue('0,00')
    await save(wrapper)

    expect(sentDetails()).toEqual({
      name: 'Aurora Capital',
      typeId: 'fund-type-1',
      segmentId: null,
      strategyClassId: 'class-undefined',
      maturityDate: null,
      administrationFeeRate: null,
      performanceFeeRate: 0,
      issuer: null,
      liquidity: null,
      fgcCoverage: null,
    })
  })

  it('sends the stored issuer, liquidity and coverage back when another field changes', async () => {
    const wrapper = mountModal(
      'FUNDS',
      fundDetail({ issuer: 'Banco Aurora', liquidity: 'DAILY', fgcCoverage: 'COVERED' }),
    )
    await flushPromises()
    expect(submitButton(wrapper).attributes('disabled')).toBeDefined()

    await control(wrapper, 'edit-holding-name').setValue('Outro nome')
    await save(wrapper)

    expect(sentDetails()).toMatchObject({
      name: 'Outro nome',
      issuer: 'Banco Aurora',
      liquidity: 'DAILY',
      fgcCoverage: 'COVERED',
    })
  })

  it('offers Sem tipo only to a holding without a type and sends it as null', async () => {
    const wrapper = mountModal('CRYPTO', cryptoDetail())
    await flushPromises()
    expect(optionTexts(wrapper, 'edit-holding-type')).toEqual(['Sem tipo', 'Moeda'])

    await control(wrapper, 'edit-holding-name').setValue('Bitcoin frio')
    await save(wrapper)

    expect(sentDetails().typeId).toBeNull()
  })

  it('renames a holding with no stored class without assigning one', async () => {
    const wrapper = mountModal('STOCKS', stockDetail({ strategyClassId: undefined }))
    await flushPromises()
    expect(valueOf(wrapper, 'edit-holding-class')).toBe('class-undefined')

    await control(wrapper, 'edit-holding-name').setValue('Outro nome')
    await save(wrapper)

    expect(sentDetails().strategyClassId).toBeNull()
  })

  it('sends a picked class and reports it', async () => {
    const wrapper = mountModal('STOCKS', stockDetail({ strategyClassId: undefined }))
    await flushPromises()

    await control(wrapper, 'edit-holding-strategy').setValue('strategy-long')
    await save(wrapper)

    const firstClassId = strategy().classes[0].id
    expect(sentDetails().strategyClassId).toBe(firstClassId)
    expect(wrapper.emitted('updated')).toHaveLength(1)
  })

  it.each([
    [
      refusal(400, { errors: ['O nome deve ter no máximo 100 caracteres'] }),
      'O nome deve ter no máximo 100 caracteres',
    ],
    [new Error('network'), 'Não foi possível salvar o investimento.'],
  ])('shows one message and stays open when saving fails', async (error, message) => {
    vi.mocked(holdingsApi.updateHoldingDetails).mockRejectedValue(error)
    const wrapper = mountModal()
    await flushPromises()

    await control(wrapper, 'edit-holding-name').setValue('Engie Brasil')
    await save(wrapper)

    expect(wrapper.findAll('.message')).toHaveLength(1)
    expect(wrapper.find('.message').text()).toBe(message)
    expect(valueOf(wrapper, 'edit-holding-name')).toBe('Engie Brasil')
    expect(wrapper.emitted('updated')).toBeUndefined()
    expect(wrapper.emitted('close')).toBeUndefined()
  })

  it('cannot be dismissed while saving', async () => {
    vi.mocked(holdingsApi.updateHoldingDetails).mockReturnValue(new Promise(() => {}))
    const wrapper = mountModal()
    await flushPromises()

    await control(wrapper, 'edit-holding-name').setValue('Engie Brasil')
    await submitButton(wrapper).trigger('click')
    const closeButton = document.body.querySelector<HTMLButtonElement>(
      'button[aria-label="Fechar"]',
    )!
    expect(closeButton.disabled).toBe(true)
    closeButton.click()
    document.body.querySelector<HTMLElement>('.modal-background')?.click()
    document.dispatchEvent(new KeyboardEvent('keyup', { key: 'Escape', keyCode: 27 }))
    await flushPromises()

    expect(wrapper.emitted('close')).toBeUndefined()
  })

  it('closes without saving when cancelled', async () => {
    const wrapper = mountModal()

    await wrapper
      .findAll('button')
      .find((button) => button.text() === 'Cancelar')!
      .trigger('click')

    expect(wrapper.emitted('close')).toHaveLength(1)
    expect(holdingsApi.updateHoldingDetails).not.toHaveBeenCalled()
  })
})
