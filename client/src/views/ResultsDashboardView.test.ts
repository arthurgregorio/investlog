import { beforeEach, describe, expect, it, vi } from 'vitest'
import { mount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createMemoryHistory, createRouter } from 'vue-router'
import ResultsDashboardView from './ResultsDashboardView.vue'
import { useResultsStore } from '@/stores/results'
import { useReinvestmentsStore } from '@/stores/reinvestments'
import IncomeModal from '@/components/investments/IncomeModal.vue'
import { incomeApi } from '@/api/income'
import { useIncomeStore } from '@/stores/income'
import { useOverviewStore } from '@/stores/overview'
import { useWalletsStore } from '@/stores/wallets'
import type { IncomeRow, ReinvestmentRow, ResultRow, ResultSummary } from '@/types'

vi.mock('@/api/results', () => ({ resultsApi: { getSummary: vi.fn(), findAll: vi.fn() } }))
vi.mock('@/api/income', () => ({ incomeApi: { remove: vi.fn(), update: vi.fn() } }))
vi.mock('@/api/reinvestments', () => ({
  reinvestmentsApi: { findAll: vi.fn(), reinvest: vi.fn() },
}))

const summary: ResultSummary = {
  displayCurrency: 'BRL',
  totalWithdrawn: 800,
  totalNetReceived: 790,
  totalProfit: 190,
  totalFees: 7,
  totalTaxes: 3,
  exitCount: 2,
  totalIncome: 0,
}

const reinvestment: ReinvestmentRow = {
  id: 'reinvestment-1',
  reinvestmentDate: '2026-09-30',
  currency: 'BRL',
  source: {
    holdingId: 'holding-1',
    kind: 'STOCKS',
    name: 'Petrobras',
    ticker: 'PETR4',
    walletId: 'wallet-1',
    walletName: 'Ações',
  },
  destination: {
    holdingId: 'holding-2',
    kind: 'FUNDS',
    name: 'Tesouro Selic',
    ticker: null,
    walletId: 'wallet-2',
    walletName: 'Fundos',
  },
  quantity: 40,
  grossAmount: 2000,
  fees: 10,
  taxes: 90,
  amount: 1900,
  profit: 500,
}

const income: IncomeRow = {
  id: 'income-1',
  holdingId: 'holding-1',
  ticker: 'BBAS3',
  holdingName: 'Banco do Brasil ON',
  holdingStatus: 'ACTIVE',
  walletId: 'wallet-1',
  walletName: 'Ações',
  walletCurrency: 'BRL',
  incomeDate: '2026-12-11',
  type: 'INTEREST_ON_EQUITY',
  grossAmount: 312,
  tax: 54.6,
  netAmount: 257.4,
}

function dialogButton(label: string) {
  return Array.from(document.body.querySelectorAll<HTMLButtonElement>('.dialog button')).find(
    (button) => button.textContent?.trim() === label,
  )!
}

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

const withdrawal: ResultRow = {
  id: 'result-1',
  kind: 'STOCKS',
  resultType: 'WITHDRAWAL',
  holdingName: 'Vale',
  ticker: 'VALE3',
  walletId: 'wallet-1',
  walletName: 'Ações',
  walletCurrency: 'BRL',
  resultDate: '2026-09-19',
  quantity: 10,
  grossAmount: 700,
  fees: 2,
  taxes: 3,
  costBasis: 600,
  netAmount: 695,
  profit: 95,
}

async function mountView(options: {
  summary: ResultSummary
  reinvestments: ReinvestmentRow[]
  totalElements?: number
  totalPages?: number
  withdrawals?: ResultRow[]
  withdrawalsTotalElements?: number
  income?: IncomeRow[]
  incomeTotalElements?: number
}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/overview/resultados', name: 'overview-results', component: ResultsDashboardView },
      { path: '/wallets', name: 'wallets', component: {} },
      { path: '/overview/resultados/proventos', name: 'income-entry', component: {} },
    ],
  })
  router.push('/overview/resultados')
  await router.isReady()

  const pinia = createTestingPinia()
  const resultsStore = useResultsStore()
  const reinvestmentsStore = useReinvestmentsStore()
  resultsStore.summary = options.summary
  reinvestmentsStore.rows = options.reinvestments
  reinvestmentsStore.totalElements = options.totalElements ?? options.reinvestments.length
  reinvestmentsStore.totalPages = options.totalPages ?? 1
  reinvestmentsStore.pageSize = 10
  reinvestmentsStore.loaded = true
  const withdrawals = options.withdrawals ?? [withdrawal]
  resultsStore.rows = withdrawals
  resultsStore.totalElements = options.withdrawalsTotalElements ?? withdrawals.length
  resultsStore.pageSize = 10
  resultsStore.loaded = true
  const incomeStore = useIncomeStore()
  incomeStore.rows = options.income ?? []
  incomeStore.totalElements = options.incomeTotalElements ?? incomeStore.rows.length
  incomeStore.pageSize = 10
  incomeStore.loaded = true

  const wrapper = mount(ResultsDashboardView, { global: { plugins: [pinia, router] } })
  await flushPromises()
  return { wrapper, router, resultsStore, reinvestmentsStore, incomeStore }
}

describe('ResultsDashboardView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('loads the summary, the first ten reinvestments and the first ten withdrawals', async () => {
    const { resultsStore, reinvestmentsStore } = await mountView({
      summary,
      reinvestments: [reinvestment],
    })

    expect(resultsStore.loadSummary).toHaveBeenCalled()
    expect(reinvestmentsStore.load).toHaveBeenCalledWith(0, 10)
    expect(resultsStore.load).toHaveBeenCalledWith(0, 10)
  })

  it('shows the five realised totals from the summary', async () => {
    const { wrapper } = await mountView({
      summary: { ...summary, totalIncome: 120 },
      reinvestments: [reinvestment],
    })

    expect(wrapper.get('[data-testid="kpi-income"]').text()).toBe('R$ 120,00')
    expect(wrapper.get('[data-testid="kpi-exits"]').text()).toBe('2 saídas · R$ 790,00 líquidos')

    expect(wrapper.get('[data-testid="kpi-withdrawn"]').text()).toBe('R$ 800,00')
    expect(wrapper.get('[data-testid="kpi-profit"]').text()).toBe('+R$ 190,00')
    expect(wrapper.get('[data-testid="kpi-fees"]').text()).toBe('R$ 7,00')
    expect(wrapper.get('[data-testid="kpi-taxes"]').text()).toBe('R$ 3,00')
  })

  it('shows both sides of each reinvestment and its result', async () => {
    const { wrapper } = await mountView({ summary, reinvestments: [reinvestment] })

    const row = wrapper.get('[data-testid="reinvestment-row"]')
    expect(row.text()).toContain('PETR4')
    expect(row.text()).toContain('Ações')
    expect(row.text()).toContain('Tesouro Selic')
    expect(row.text()).toContain('Fundos')
    expect(row.text()).toContain('+R$ 500,00')
  })

  it('offers pagination only when there is more than one page', async () => {
    const single = await mountView({ summary, reinvestments: [reinvestment] })
    expect(single.wrapper.find('[aria-label="Próxima página"]').exists()).toBe(false)

    const several = await mountView({
      summary,
      reinvestments: [reinvestment],
      totalElements: 25,
      totalPages: 3,
    })
    expect(
      several.wrapper.find('[data-testid="reinvestments"] [aria-label="Próxima página"]').exists(),
    ).toBe(true)
    expect(
      several.wrapper.find('[data-testid="withdrawals"] [aria-label="Próxima página"]').exists(),
    ).toBe(false)
    expect(several.wrapper.find('[data-testid="withdrawals"]').exists()).toBe(true)
  })

  it('loads the next page of ten when paginating forward', async () => {
    const { wrapper, reinvestmentsStore, resultsStore } = await mountView({
      summary,
      reinvestments: [reinvestment],
      totalElements: 25,
      totalPages: 3,
    })
    vi.mocked(resultsStore.load).mockClear()

    await wrapper
      .get('[data-testid="reinvestments"] [aria-label="Próxima página"]')
      .trigger('click')
    await flushPromises()

    expect(reinvestmentsStore.load).toHaveBeenLastCalledWith(1, 10)
    expect(resultsStore.load).not.toHaveBeenCalled()
  })

  it('renders the Resgates card below the Reinvestimentos card', async () => {
    const { wrapper } = await mountView({ summary, reinvestments: [reinvestment] })

    const cards = wrapper.findAll(
      '[data-testid="income"], [data-testid="reinvestments"], [data-testid="withdrawals"]',
    )
    expect(cards.map((card) => card.attributes('data-testid'))).toEqual([
      'income',
      'reinvestments',
      'withdrawals',
    ])
    const withdrawalsCard = wrapper.get('[data-testid="withdrawals"]')
    expect(withdrawalsCard.text()).toContain('Resgates')
    expect(withdrawalsCard.text()).toContain('Do mais recente para o mais antigo')
  })

  it('lists each withdrawal with its result', async () => {
    const { wrapper } = await mountView({ summary, reinvestments: [reinvestment] })

    const row = wrapper.get('[data-testid="withdrawal-row"]')
    expect(row.text()).toContain('VALE3')
    expect(row.text()).toContain('Vale · Ações')
    expect(row.text()).toContain('R$ 70,00')
    expect(row.text()).toContain('+R$ 95,00')
  })

  it('pages through the withdrawals ten at a time', async () => {
    const { wrapper, reinvestmentsStore, resultsStore } = await mountView({
      summary,
      reinvestments: [reinvestment],
      withdrawalsTotalElements: 25,
    })
    vi.mocked(reinvestmentsStore.load).mockClear()

    await wrapper.get('[data-testid="withdrawals"] [aria-label="Próxima página"]').trigger('click')
    await flushPromises()

    expect(resultsStore.load).toHaveBeenLastCalledWith(1, 10)
    expect(reinvestmentsStore.load).not.toHaveBeenCalled()
  })

  it('explains the missing withdrawals when only reinvestments were recorded', async () => {
    const { wrapper } = await mountView({
      summary,
      reinvestments: [reinvestment],
      withdrawals: [],
    })

    expect(wrapper.get('[data-testid="withdrawals"]').text()).toContain('Nenhum resgate')
    expect(wrapper.find('[data-testid="withdrawal-row"]').exists()).toBe(false)
  })

  it('shows an empty state instead of zeroed totals when nothing was realised', async () => {
    const { wrapper } = await mountView({
      summary: {
        ...summary,
        totalWithdrawn: 0,
        totalProfit: 0,
        totalFees: 0,
        totalTaxes: 0,
        exitCount: 0,
      },
      reinvestments: [],
    })

    expect(wrapper.find('[data-testid="results-empty"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="kpi-withdrawn"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="reinvestments"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="withdrawals"]').exists()).toBe(false)
  })

  it('explains the missing reinvestments when only withdrawals were recorded', async () => {
    const { wrapper } = await mountView({ summary, reinvestments: [] })

    expect(wrapper.find('[data-testid="kpi-withdrawn"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="reinvestments"]').text()).toContain('Nenhum reinvestimento')
  })

  it('shows the payments when there are no exits at all', async () => {
    const { wrapper } = await mountView({
      summary: { ...summary, exitCount: 0, totalIncome: 257.4 },
      reinvestments: [],
      withdrawals: [],
      income: [
        income,
        { ...income, id: 'income-2', ticker: 'FIQE3', holdingStatus: 'COMPLETED', tax: 0 },
      ],
    })

    expect(wrapper.find('[data-testid="results-empty"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="kpi-exits"]').text()).toBe('0 saídas · R$ 790,00 líquidos')
    const rows = wrapper.findAll('[data-testid="income-row"]')
    const active = rows.find((row) => row.text().includes('BBAS3'))
    const sold = rows.find((row) => row.text().includes('FIQE3'))
    expect(active!.text()).toContain('11/12/2026')
    expect(active!.text()).toContain('Banco do Brasil ON · Ações')
    expect(active!.text()).toContain('JCP')
    expect(active!.text()).toContain('R$ 312,00')
    expect(active!.text()).toContain('R$ 54,60')
    expect(active!.text()).toContain('R$ 257,40')
    expect(active!.text()).not.toContain('Vendida')
    expect(sold!.text()).toContain('Vendida')
    expect(sold!.get('[data-testid="income-row-tax"]').text()).toBe('—')
  })

  it('counts a single exit in the singular', async () => {
    const { wrapper } = await mountView({
      summary: { ...summary, exitCount: 1 },
      reinvestments: [],
    })

    expect(wrapper.get('[data-testid="kpi-exits"]').text()).toContain('1 saída ·')
  })

  it('loads the first ten payments and pages through them', async () => {
    const { wrapper, incomeStore } = await mountView({
      summary,
      reinvestments: [],
      income: [income],
      incomeTotalElements: 41,
    })
    expect(incomeStore.load).toHaveBeenCalledWith(0, 10)

    await wrapper.get('[data-testid="income"] [aria-label="Próxima página"]').trigger('click')

    expect(incomeStore.load).toHaveBeenLastCalledWith(1, 10)
  })

  it.each([
    ['the header', '[data-testid="register-income"]'],
    ['the empty payments card', '[data-testid="income"] button'],
  ])('opens the entry page from %s', async (_place, selector) => {
    const { wrapper, router } = await mountView({ summary, reinvestments: [] })
    expect(wrapper.get('[data-testid="income"]').text()).toContain('Nenhum provento')

    await wrapper.get(selector).trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('income-entry')
  })

  it('edits a payment and reloads everything it touches', async () => {
    const { wrapper, incomeStore, resultsStore } = await mountView({
      summary,
      reinvestments: [],
      income: [income],
    })

    await wrapper.get('[data-testid="income-edit"]').trigger('click')
    const modal = wrapper.findComponent(IncomeModal)
    expect(modal.props()).toMatchObject({ holdingLabel: 'BBAS3', entry: income })
    modal.vm.$emit('saved', income)
    modal.vm.$emit('close')
    await flushPromises()

    expect(resultsStore.loadSummaryIfStale).toHaveBeenCalled()
    expect(incomeStore.invalidate).toHaveBeenCalled()
    expect(useWalletsStore().invalidate).toHaveBeenCalled()
    expect(useOverviewStore().invalidate).toHaveBeenCalled()
    expect(wrapper.findComponent(IncomeModal).exists()).toBe(false)
  })

  it('removes a payment after confirming', async () => {
    vi.mocked(incomeApi.remove).mockResolvedValue()
    const { wrapper, incomeStore } = await mountView({
      summary,
      reinvestments: [],
      income: [income],
    })

    await wrapper.get('[data-testid="income-remove"]').trigger('click')
    await flushPromises()
    expect(document.body.querySelector('.dialog')!.textContent).toContain(
      'Esta ação não pode ser desfeita.',
    )
    dialogButton('Remover').click()
    await flushPromises()

    expect(incomeApi.remove).toHaveBeenCalledWith('wallet-1', 'holding-1', 'income-1')
    expect(incomeStore.invalidate).toHaveBeenCalled()
  })

  it('changes nothing when the removal is refused', async () => {
    vi.mocked(incomeApi.remove).mockRejectedValue(new Error('409'))
    const { wrapper, incomeStore } = await mountView({
      summary,
      reinvestments: [],
      income: [income],
    })

    await wrapper.get('[data-testid="income-remove"]').trigger('click')
    await flushPromises()
    dialogButton('Remover').click()
    await flushPromises()

    expect(incomeStore.invalidate).not.toHaveBeenCalled()
  })

  it('shows the loading overlay only while the results summary is loading', async () => {
    const { wrapper, resultsStore } = await mountView({ summary, reinvestments: [reinvestment] })

    expect(wrapper.find('.loading-overlay').exists()).toBe(false)

    resultsStore.summaryLoading = true
    await flushPromises()
    expect(wrapper.findAll('.loading-overlay')).toHaveLength(1)

    resultsStore.summaryLoading = false
    await flushPromises()
    expect(wrapper.find('.loading-overlay').exists()).toBe(false)
  })

  it('covers the withdrawals load with the page loading overlay', async () => {
    const { wrapper, resultsStore } = await mountView({ summary, reinvestments: [reinvestment] })

    resultsStore.loading = true
    await flushPromises()
    expect(wrapper.findAll('.loading-overlay')).toHaveLength(1)

    resultsStore.loading = false
    await flushPromises()
    expect(wrapper.find('.loading-overlay').exists()).toBe(false)
  })
})

describe('ResultsDashboardView load failure', () => {
  const summary: ResultSummary = {
    displayCurrency: 'BRL',
    exitCount: 1,
    totalWithdrawn: 10,
    totalNetReceived: 10,
    totalIncome: 0,
    totalProfit: 1,
    totalFees: 0,
    totalTaxes: 0,
  }

  it('shows one error for the summary and retries it', async () => {
    const { wrapper } = await mountView({ summary, reinvestments: [] })
    const resultsStore = useResultsStore()
    resultsStore.summaryError = new Error('500')
    await flushPromises()

    expect(wrapper.findAll('[data-testid="load-error"]')).toHaveLength(1)
    expect(wrapper.find('[data-testid="withdrawals"]').exists()).toBe(false)
    await wrapper.get('[data-testid="load-error"] button').trigger('click')

    expect(resultsStore.loadSummaryIfStale).toHaveBeenCalled()
  })

  it('shows an error in each table that failed and retries it alone', async () => {
    const { wrapper } = await mountView({ summary, reinvestments: [] })
    const tables = [
      { card: 'income', store: useIncomeStore() },
      { card: 'reinvestments', store: useReinvestmentsStore() },
      { card: 'withdrawals', store: useResultsStore() },
    ]
    tables.forEach(({ store }) => {
      store.loaded = true
      store.error = new Error('500')
    })
    await flushPromises()

    const errors = wrapper.findAll('[data-testid="load-error"]')
    expect(errors).toHaveLength(3)
    expect(wrapper.text()).not.toContain('Nenhum resgate')
    for (const { card, store } of tables) {
      vi.mocked(store.loadIfStale).mockClear()
      await wrapper
        .get(`[data-testid="${card}"] [data-testid="load-error"] button`)
        .trigger('click')
      expect(store.loadIfStale).toHaveBeenCalledOnce()
    }
  })
})
