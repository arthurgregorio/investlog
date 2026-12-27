import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createMemoryHistory, createRouter } from 'vue-router'
import FixedIncomeView from './FixedIncomeView.vue'
import { fixedIncomeApi } from '@/api/fixedIncome'
import { fmt } from '@/composables/useFormat'
import { invalidateConvertedAmounts } from '@/stores/invalidatePortfolio'
import type { FixedIncomeFund, FixedIncomeSummary, IssuerExposure } from '@/types'

vi.mock('@/api/fixedIncome', () => ({ fixedIncomeApi: { find: vi.fn() } }))

function issuer(overrides: Partial<IssuerExposure>): IssuerExposure {
  return {
    issuer: 'Banco Serrano',
    fundCount: 1,
    coveredAmount: 0,
    notCoveredAmount: 0,
    totalAmount: 1000,
    netWorthPercentage: 1,
    treasury: false,
    fgcExcessAmount: 0,
    fgcRemainingAmount: null,
    concentrationPercentage: 0,
    overConcentration: false,
    ...overrides,
  }
}

function fund(overrides: Partial<FixedIncomeFund>): FixedIncomeFund {
  return {
    holdingId: 'holding-1',
    walletId: 'wallet-1',
    name: 'CDB',
    issuer: 'Banco Aurora',
    maturityDate: null,
    daysToMaturity: null,
    currentValue: 1000,
    ...overrides,
  }
}

function summary(overrides: Partial<FixedIncomeSummary> = {}): FixedIncomeSummary {
  return {
    currency: 'BRL',
    netWorth: 1000000,
    fgcLimit: 250000,
    concentration: { enabled: true, limitPercentage: 10 },
    withIssuer: { amount: 500000, issuerCount: 4, fundCount: 6 },
    covered: { guaranteedAmount: 270000, excessAmount: 26000 },
    maturingIn12Months: { amount: 26410, fundCount: 3, nextMaturityDate: '2027-01-19' },
    withoutIssuer: { amount: 100000, fundCount: 2 },
    issuers: [
      issuer({
        issuer: 'Banco Aurora',
        fundCount: 3,
        coveredAmount: 276000,
        notCoveredAmount: 40000,
        totalAmount: 316000,
        fgcExcessAmount: 26000,
        fgcRemainingAmount: 0,
      }),
      issuer({
        issuer: 'Copasa',
        notCoveredAmount: 112000,
        totalAmount: 112000,
        netWorthPercentage: 11.2,
        concentrationPercentage: 11.2,
        overConcentration: true,
      }),
      issuer({ issuer: 'Tesouro Nacional', fundCount: 2, treasury: true }),
      issuer({ coveredAmount: 20000, fgcRemainingAmount: 230000 }),
      issuer({ issuer: 'Taesa', netWorthPercentage: null }),
    ],
    funds: [
      fund({ holdingId: 'a', name: 'Vencido', maturityDate: '2026-12-15', daysToMaturity: -11 }),
      fund({ holdingId: 'b', name: 'Hoje', maturityDate: '2026-12-26', daysToMaturity: 0 }),
      fund({ holdingId: 'c', name: 'Perto', maturityDate: '2027-01-19', daysToMaturity: 24 }),
      fund({ holdingId: 'd', name: 'Longe', maturityDate: '2029-03-15', daysToMaturity: 810 }),
      fund({ holdingId: 'e', name: 'Sem data', issuer: null }),
    ],
    ...overrides,
  }
}

let activeWrapper: VueWrapper | undefined
const router = createRouter({
  history: createMemoryHistory(),
  routes: ['/', '/investments', '/notifications'].map((path) => ({
    path,
    name: path.slice(1) || 'home',
    component: { template: '<div />' },
  })),
})

async function mountView(data: FixedIncomeSummary = summary()) {
  vi.mocked(fixedIncomeApi.find).mockResolvedValue(data)
  await router.push('/')
  activeWrapper = mount(FixedIncomeView, {
    global: { plugins: [createTestingPinia({ stubActions: false }), router] },
    attachTo: document.body,
  })
  await flushPromises()
  return activeWrapper
}

function textsOf(wrapper: VueWrapper, testId: string) {
  return wrapper.findAll(`[data-testid="${testId}"]`).map((element) => squash(element.text()))
}

function squash(text: string) {
  return text.replace(/\s+/g, '')
}

function textOf(wrapper: VueWrapper, testId: string) {
  return squash(wrapper.get(`[data-testid="${testId}"]`).text())
}

function maturityRow(wrapper: VueWrapper, fundName: string) {
  return textsOf(wrapper, 'maturity-row').find((text) => text.includes(fundName))
}

describe('FixedIncomeView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  it('shows the four totals with their footnotes', async () => {
    const wrapper = await mountView()

    expect(wrapper.get('[data-testid="page-title"]').text()).toBe('Renda fixa')
    expect(wrapper.get('[data-testid="kpi-with-issuer"]').text()).toBe(
      fmt.money(500000, 'BRL', { compact: true }),
    )
    expect(wrapper.findAll('[data-testid="kpi-foot"]').map((foot) => foot.text())).toEqual([
      '4 emissores · 6 fundos',
      `${fmt.money(26000, 'BRL', { compact: true })} acima do limite por emissor`,
      '3 fundos · próximo em 19/01/2027',
      '2 fundos não entram na análise',
    ])
  })

  it('writes singular footnotes and leaves out an empty excess and maturity', async () => {
    const wrapper = await mountView(
      summary({
        withIssuer: { amount: 1, issuerCount: 1, fundCount: 1 },
        covered: { guaranteedAmount: 0, excessAmount: 0 },
        maturingIn12Months: { amount: 0, fundCount: 0, nextMaturityDate: null },
        withoutIssuer: { amount: 1, fundCount: 1 },
      }),
    )

    expect(wrapper.findAll('[data-testid="kpi-foot"]').map((foot) => foot.text())).toEqual([
      '1 emissor · 1 fundo',
      '',
      '0 fundos',
      '1 fundo não entra na análise',
    ])
  })

  it('warns about each issuer over the FGC ceiling and over the concentration limit', async () => {
    const wrapper = await mountView()

    expect(textsOf(wrapper, 'fgc-warning')).toHaveLength(1)
    const ceiling = textOf(wrapper, 'fgc-warning')
    expect(ceiling).toContain(squash(`Banco Aurora passa do limite do FGC em ${fmt.money(26000)}`))
    expect(ceiling).toContain(squash(`a garantia vai até ${fmt.money(250000)} por conglomerado.`))
    const concentration = textOf(wrapper, 'concentration-warning')
    expect(concentration).toContain(
      squash('Copasa concentra 11,2% do patrimônio sem cobertura do FGC'),
    )
    expect(concentration).toContain(squash('acima do seu alerta de 10% por emissor.'))
  })

  it('opens the concentration setting from the warning', async () => {
    const wrapper = await mountView()

    await wrapper
      .findAll('button')
      .find((button) => button.text() === 'Ajustar limite')!
      .trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.fullPath).toBe('/notifications#concentration')
  })

  it('lists each issuer with its use of the ceiling and the funds without one last', async () => {
    const wrapper = await mountView()

    expect(textsOf(wrapper, 'fgc-limit')).toEqual(
      [
        `${fmt.money(26000)} acima`,
        '—',
        'Garantia do Tesouro',
        `${fmt.money(230000)} livres`,
        '—',
      ].map(squash),
    )
    expect(textOf(wrapper, 'without-issuer-row')).toContain(
      squash('Sem emissor informado 2 fundos'),
    )
    expect(textOf(wrapper, 'without-issuer-row')).toContain(squash('10,0%'))
    expect(textOf(wrapper, 'issuer-exposure')).toContain(
      squash('aviso acima de 10% sem cobertura · Alterar'),
    )
  })

  it('says that the concentration warning is off', async () => {
    const wrapper = await mountView(
      summary({ concentration: { enabled: false, limitPercentage: 10 } }),
    )

    expect(textOf(wrapper, 'issuer-exposure')).toContain(squash('aviso de concentração desligado'))
  })

  it('groups the maturity ladder into overdue, years and undated', async () => {
    const wrapper = await mountView()

    expect(textsOf(wrapper, 'maturity-year')).toEqual(
      [
        `2026 ${fmt.money(1000)} 1 fundo`,
        `2027 ${fmt.money(1000)} 1 fundo`,
        `2029 ${fmt.money(1000)} 1 fundo`,
      ].map(squash),
    )
    expect(textsOf(wrapper, 'maturity-group')).toEqual(
      [
        `Vencidos · ${fmt.money(1000)}`,
        `2026 · ${fmt.money(1000)}`,
        `2027 · ${fmt.money(1000)}`,
        `2029 · ${fmt.money(1000)}`,
        `Sem vencimento · ${fmt.money(1000)}`,
      ].map(squash),
    )
    expect(maturityRow(wrapper, 'Hoje')).toContain(squash('26/12/2026 · hoje'))
    expect(maturityRow(wrapper, 'Perto')).toContain(squash('19/01/2027 · 24 dias'))
    const distant = maturityRow(wrapper, 'Longe')
    expect(distant).toContain(squash('15/03/2029'))
    expect(distant).not.toContain('dias')
  })

  it('shows both empty states and no totals without issuers or maturities', async () => {
    const wrapper = await mountView(
      summary({
        withIssuer: { amount: 0, issuerCount: 0, fundCount: 0 },
        issuers: [],
        funds: [fund({ issuer: null })],
      }),
    )

    expect(wrapper.find('[data-testid="kpi-card"]').exists()).toBe(false)
    expect(wrapper.text()).toContain('Nenhum emissor informado')
    expect(wrapper.text()).toContain('Nenhum vencimento informado')

    await wrapper
      .findAll('button')
      .find((button) => button.text() === 'Ir para os investimentos')!
      .trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('investments')
  })

  it('loads again after the display currency changes', async () => {
    await mountView()
    vi.mocked(fixedIncomeApi.find).mockResolvedValue(summary({ currency: 'USD' }))

    invalidateConvertedAmounts()
    await flushPromises()

    expect(fixedIncomeApi.find).toHaveBeenCalledTimes(2)
  })

  it('says so when a reload fails over a summary already on screen', async () => {
    const wrapper = await mountView()
    vi.mocked(fixedIncomeApi.find).mockRejectedValue(new Error('offline'))

    invalidateConvertedAmounts()
    await flushPromises()

    expect(wrapper.find('[data-testid="load-error"]').exists()).toBe(true)
  })

  it('offers to try again when the load fails', async () => {
    vi.mocked(fixedIncomeApi.find).mockRejectedValue(new Error('offline'))
    await router.push('/')
    activeWrapper = mount(FixedIncomeView, {
      global: { plugins: [createTestingPinia({ stubActions: false }), router] },
    })
    await flushPromises()
    expect(activeWrapper.find('[data-testid="load-error"]').exists()).toBe(true)

    vi.mocked(fixedIncomeApi.find).mockResolvedValue(summary())
    await activeWrapper.get('[data-testid="load-error"] button').trigger('click')
    await flushPromises()

    expect(activeWrapper.find('[data-testid="load-error"]').exists()).toBe(false)
  })
})
