import { describe, expect, it, vi, beforeEach } from 'vitest'
import { mount } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import { createRouter, createMemoryHistory } from 'vue-router'
import WalletDetailView from './WalletDetailView.vue'
import HoldingsTable from '@/components/investments/HoldingsTable.vue'
import TransferCashModal from '@/components/wallets/TransferCashModal.vue'
import MoveHoldingsModal from '@/components/investments/MoveHoldingsModal.vue'
import WithdrawCashModal from '@/components/wallets/WithdrawCashModal.vue'
import { invalidatePortfolio } from '@/stores/invalidatePortfolio'
import { useWalletDetailStore } from '@/stores/walletDetail'
import { useHoldingsListStore } from '@/stores/holdingsList'
import { useAuthStore } from '@/stores/auth'
import { useWalletLedgerStore } from '@/stores/walletLedger'
import { useWalletsStore } from '@/stores/wallets'
import { useReinvestmentsStore } from '@/stores/reinvestments'
import { holdingsApi } from '@/api/holdings'
import type { HoldingRow, WalletDetail, WalletLedgerEntry } from '@/types'
import { expectDialogShowsLiterally } from '@/test/expectDialogShowsLiterally'
import { setPhoneViewport } from '@/test/viewport'
import { holdingRow } from '@/test/holdingRowFixture'
import { pagedResponse } from '@/test/pagedResponseFixture'
import { walletResponse } from '@/test/walletResponseFixture'
import { buttonByText } from '@/test/queries'
import WalletHighlightCard from '@/components/wallets/WalletHighlightCard.vue'
import Card from '@/components/ui/Card.vue'

vi.mock('@/api/walletMoves', () => ({ walletMovesApi: { move: vi.fn() } }))
vi.mock('@/api/walletLedger', () => ({ walletLedgerApi: { findAll: vi.fn() } }))
vi.mock('@/api/reinvestments', () => ({
  reinvestmentsApi: { findAll: vi.fn(), reinvest: vi.fn() },
}))
vi.mock('@/api/walletDetail', () => ({ walletDetailApi: { get: vi.fn() } }))
vi.mock('@/api/wallets', () => ({
  walletsApi: { findAll: vi.fn(), create: vi.fn(), update: vi.fn(), remove: vi.fn() },
}))
vi.mock('@/api/holdings', () => ({
  holdingsApi: {
    findAll: vi.fn(),
    findAllForReport: vi.fn(),
    getStockHolding: vi.fn(),
    getCryptoHolding: vi.fn(),
    getFundHolding: vi.fn(),
    getStockLedger: vi.fn().mockResolvedValue({ content: [], number: 0, last: true }),
    getCryptoLedger: vi.fn().mockResolvedValue({ content: [], number: 0, last: true }),
    getFundLedger: vi.fn().mockResolvedValue({ content: [], number: 0, last: true }),
  },
}))

function detailOf(overrides: Partial<WalletDetail> = {}): WalletDetail {
  return {
    id: 'wallet-1',
    name: 'Detail Wallet',
    kind: 'STOCKS',
    currency: 'BRL',
    currentValue: 4750,
    totalInvested: 4500,
    gain: 250,
    gainPct: 5.5556,
    cash: 0,
    series: [],
    dayChange: null,
    weekChange: null,
    monthChange: null,
    bestPerformer: null,
    worstPerformer: null,
    largestHoldingName: null,
    largestHoldingShare: null,
    activity: {
      lastTransactionDate: null,
      lastTransactionName: null,
      lastTransactionAmount: null,
      transactionCount: 0,
      walletAgeInDays: null,
      investmentCount: 2,
    },
    ...overrides,
  }
}

const mockRow = holdingRow({
  walletName: 'Detail Wallet',
  quantity: 100,
  costBasis: 3500,
  currentPrice: 38.5,
  currentValue: 3850,
  gain: 350,
  gainPct: 10,
})

function control(wrapper: ReturnType<typeof mount>, testId: string) {
  const element = wrapper.find(`[data-testid="${testId}"]`)
  return ['INPUT', 'SELECT'].includes(element.element.tagName)
    ? element
    : element.find('input, select')
}

function headerCell(wrapper: ReturnType<typeof mount>, label: string) {
  return wrapper.findAll('thead th').find((cell) => cell.text() === label)!
}

function holdingRowOf(wrapper: ReturnType<typeof mount>, ticker: string) {
  return wrapper
    .findAll('[data-testid="holding-row"]')
    .find((row) => row.get('[data-testid="open-holding"]').text() === ticker)!
}

function flushPromises() {
  return new Promise((resolve) => setTimeout(resolve, 0))
}

async function mountView(
  detail: WalletDetail | null,
  rows: HoldingRow[] = [mockRow],
  loaded = true,
  isAdmin = true,
  ledgerEntries: WalletLedgerEntry[] = [],
) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/wallets', name: 'wallets', component: { template: '<div />' } },
      { path: '/wallets/:id', name: 'wallet-detail', component: WalletDetailView },
      { path: '/investments', name: 'investments', component: { template: '<div />' } },
    ],
  })
  const pinia = createTestingPinia()

  router.push('/wallets/wallet-1')
  await router.isReady()

  const wrapper = mount(WalletDetailView, {
    global: { plugins: [pinia, router] },
    attachTo: document.body,
  })

  const walletDetailStore = useWalletDetailStore()
  const holdingsListStore = useHoldingsListStore()
  const authStore = useAuthStore()
  authStore.session = {
    name: 'Admin',
    email: 'admin@admin.com',
    role: isAdmin ? 'ADMIN' : 'USER',
    status: 'APPROVED',
    authProvider: 'LOCAL',
    demoModeEnabled: false,
  }
  walletDetailStore.detail = detail
  holdingsListStore.rows = rows
  holdingsListStore.loaded = loaded
  const walletLedgerStore = useWalletLedgerStore()
  walletLedgerStore.rows = ledgerEntries
  walletLedgerStore.loaded = true

  await flushPromises()
  return { wrapper, router, walletDetailStore, holdingsListStore, walletLedgerStore }
}

describe('WalletDetailView', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(holdingsApi.findAllForReport).mockResolvedValue([])
  })

  it('loads every holding of the wallet for the allocation donut, not just the current page', async () => {
    await mountView(detailOf())

    expect(holdingsApi.findAllForReport).toHaveBeenCalledTimes(1)
    expect(holdingsApi.findAllForReport).toHaveBeenCalledWith(
      { walletId: 'wallet-1' },
      { inlineErrorStatuses: 'any' },
    )
  })

  it('renders the allocation legend from the report rows and toggles without another request', async () => {
    vi.mocked(holdingsApi.findAllForReport).mockResolvedValue([
      { ...mockRow, id: 'a', ticker: 'AAAA3', costBasis: 700, currentValue: 250 },
      { ...mockRow, id: 'b', ticker: 'BBBB3', costBasis: 200, currentValue: 750 },
    ])
    const { wrapper } = await mountView(detailOf())

    const entries = () =>
      wrapper
        .find('[data-testid="allocation-card"]')
        .findAll('[data-testid="allocation-legend-entry"]')
        .map((entry) => entry.text())
    expect(entries()[0]).toContain('BBBB3')
    expect(entries()[0]).toContain('75,00%')

    await wrapper.find('[data-testid="allocation-metric-costBasis"]').trigger('click')
    expect(entries()[0]).toContain('AAAA3')
    expect(entries()[0]).toContain('77,78%')

    await wrapper.find('[data-testid="allocation-metric-currentValue"]').trigger('click')
    expect(entries()[0]).toContain('BBBB3')
    expect(holdingsApi.findAllForReport).toHaveBeenCalledTimes(1)
  })

  it.each(['STOCKS', 'CRYPTO', 'FUNDS'] as const)(
    'offers the by-segment grouping on a %s wallet',
    async (kind) => {
      vi.mocked(holdingsApi.findAllForReport).mockResolvedValue([mockRow])

      const { wrapper } = await mountView(detailOf({ kind }))

      expect(
        wrapper
          .find('[data-testid="allocation-card"] [data-testid="allocation-grouping-segment"]')
          .exists(),
      ).toBe(true)
    },
  )

  it('shows the allocation empty state for a wallet with no holdings', async () => {
    const { wrapper } = await mountView(detailOf())

    expect(wrapper.find('[data-testid="allocation-card"]').text()).toContain(
      'Nenhum investimento nesta carteira',
    )
    expect(wrapper.find('canvas').exists()).toBe(false)
  })

  it('loads the wallet ledger on mount', async () => {
    const { walletLedgerStore } = await mountView(detailOf())

    expect(walletLedgerStore.load).toHaveBeenCalledWith('wallet-1', 0)
  })

  it('lists every event of the wallet in its own currency', async () => {
    const { wrapper } = await mountView(detailOf(), [mockRow], true, true, [
      {
        id: 'result-1',
        date: '2026-09-21',
        type: 'WITHDRAWAL',
        kind: 'STOCKS',
        holdingId: 'holding-1',
        holdingName: 'Itaú',
        ticker: 'ITUB4',
        quantity: 5,
        amount: 150,
        profit: 20,
        counterpartName: null,
        originalAmount: null,
        originalCurrency: null,
        rate: null,
        cashUsed: null,
        newMoney: null,
        cashBalance: 0,
        incomeType: null,
        tax: null,
      },
      {
        id: 'move-out',
        date: '2026-09-20',
        type: 'MOVE_OUT',
        kind: 'STOCKS',
        holdingId: 'holding-2',
        holdingName: 'Vale',
        ticker: 'VALE3',
        quantity: null,
        amount: null,
        profit: null,
        counterpartName: 'Outra carteira',
        originalAmount: null,
        originalCurrency: null,
        rate: null,
        cashUsed: null,
        newMoney: null,
        cashBalance: 0,
        incomeType: null,
        tax: null,
      },
    ])

    const rows = wrapper.findAll('[data-testid="ledger-row"]')
    expect(rows).toHaveLength(2)
    const rowOfEvent = (event: string) =>
      rows.find((row) => row.get('[data-testid="ledger-event"]').text() === event)!
    const withdrawal = rowOfEvent('Resgate')
    const moveOut = rowOfEvent('Saída')
    expect(withdrawal.text()).toContain('ITUB4')
    expect(withdrawal.text()).toContain('Resgate')
    expect(withdrawal.get('[data-testid="ledger-amount"]').text()).toContain('150,00')
    expect(moveOut.text()).toContain('Saída')
    expect(moveOut.text()).toContain('Outra carteira')
    expect(moveOut.text()).toContain('Tudo')
  })

  it('shows an empty ledger when nothing was recorded', async () => {
    const { wrapper } = await mountView(detailOf())

    const emptyState = wrapper.find(
      '[data-testid="wallet-ledger"] [data-testid="wallet-ledger-empty"]',
    )
    expect(emptyState.text()).toContain('Nenhuma movimentação')
  })

  it('opens the move modal from the Ações dropdown with this wallet as the fixed origin', async () => {
    vi.mocked(holdingsApi.findAll).mockResolvedValue(pagedResponse([mockRow], { size: 500 }))
    const { wrapper } = await mountView(detailOf())
    const walletsStore = useWalletsStore()
    const wallet = walletResponse({
      name: 'Detail Wallet',
      holdingCount: 1,
      totalInvested: 4500,
      currentValue: 4750,
      gain: 250,
      gainPct: 5.5556,
    })
    walletsStore.wallets = [wallet]
    walletsStore.walletById = (id: string) => (id === wallet.id ? wallet : undefined)

    await wrapper.find('[data-testid="wallet-move"]').trigger('click')
    await flushPromises()
    await flushPromises()

    expect(wrapper.text()).toContain('Mover investimentos')
    expect(wrapper.find('[data-testid="move-origin"]').exists()).toBe(false)
    expect(holdingsApi.findAll).toHaveBeenCalledWith({ walletId: 'wallet-1', size: 500 })
    const selectedItems = wrapper
      .findAll('[data-testid="move-item"]')
      .filter((item) => item.classes().includes('is-selected'))
    expect(selectedItems).toHaveLength(0)
  })

  it('gives each holding row the drawer button and the buy and price buttons, with no wallet column', async () => {
    const { wrapper } = await mountView(detailOf())

    const row = wrapper.find('[data-testid="holding-row"]')
    expect(row.get('button[data-testid="open-holding"]').text()).toBe('PETR4')
    expect(row.find('[data-testid="row-add-position"]').exists()).toBe(true)
    expect(row.find('[data-testid="row-update-price"]').exists()).toBe(true)
    expect(row.find('[data-testid="wallet-ref"]').exists()).toBe(false)
    expect(row.find('[class*="mdi-chevron"]').exists()).toBe(false)
  })

  it('puts the investments and the wallet ledger in one tabbed card, investments first', async () => {
    const { wrapper, holdingsListStore, walletLedgerStore } = await mountView(detailOf())
    holdingsListStore.totalElements = 7
    walletLedgerStore.totalElements = 3
    await flushPromises()

    const card = wrapper.find('[data-testid="wallet-tabs"]')
    const tabs = card.findAll('[role="tab"]')
    expect(tabs).toHaveLength(2)
    expect(tabs[0].text()).toMatch(/^Investimentos\s*7$/)
    expect(tabs[1].text()).toMatch(/^Movimentações\s*3$/)
    expect(tabs[0].attributes('aria-selected')).toBe('true')
    expect(card.find('[data-testid="wallet-ledger"]').exists()).toBe(true)
    expect(card.find('table[data-testid="data-table"]').exists()).toBe(true)
  })

  it('switches to the move history tab', async () => {
    const { wrapper } = await mountView(detailOf())

    const tab = (label: string) =>
      wrapper.findAll('[role="tab"]').find((candidate) => candidate.text().startsWith(label))!
    await tab('Movimentações').trigger('click')
    await flushPromises()

    expect(tab('Investimentos').attributes('aria-selected')).toBe('false')
    expect(tab('Movimentações').attributes('aria-selected')).toBe('true')
  })

  it('labels each delta chip with its period when there is history', async () => {
    const { wrapper } = await mountView(
      detailOf({
        series: [
          {
            snapshotDate: '2026-09-19',
            currentValue: 4750,
            totalInvested: 4500,
            gain: 250,
            gainPct: 5.5,
          },
        ],
        dayChange: 10,
        weekChange: 20,
        monthChange: 30,
      }),
    )

    const deltas = wrapper.find('[data-testid="wallet-deltas"]').text()
    expect(deltas).toContain('1 dia')
    expect(deltas).toContain('7 dias')
    expect(deltas).toContain('30 dias')
  })

  it('hides the delta chips when there is no history', async () => {
    const { wrapper } = await mountView(detailOf({ series: [] }))

    expect(wrapper.find('[data-testid="wallet-deltas"]').exists()).toBe(false)
  })

  it('loads the detail and the wallet-scoped holdings on mount', async () => {
    const { walletDetailStore, holdingsListStore } = await mountView(detailOf())

    expect(walletDetailStore.load).toHaveBeenCalledWith('wallet-1')
    expect(holdingsListStore.loadKind).toHaveBeenCalledWith('all', 0, {
      walletId: 'wallet-1',
      size: 10,
      sort: 'gainPct,desc',
    })
  })

  it('sorts the investments by Ativo, Preço atual, Valor atual and Resultado, highest result first', async () => {
    const { wrapper } = await mountView(detailOf())

    const sortableHeaders = wrapper
      .findAll('thead th')
      .filter((cell) => cell.find('[data-testid="sort-icon"]').exists())
    expect(sortableHeaders.map((cell) => cell.text())).toEqual([
      'Ativo',
      'Preço atual',
      'Valor atual',
      'Resultado',
    ])
    expect(headerCell(wrapper, 'Resultado').get('[data-testid="sort-icon"]').classes()).toContain(
      'sort-icon-active',
    )
  })

  it('reloads the first page with the toggled sort when a header is clicked', async () => {
    const { wrapper, holdingsListStore } = await mountView(detailOf())
    vi.mocked(holdingsListStore.loadKind).mockClear()

    await headerCell(wrapper, 'Ativo').trigger('click')
    await headerCell(wrapper, 'Ativo').trigger('click')

    expect(vi.mocked(holdingsListStore.loadKind).mock.calls).toEqual([
      ['all', 0, { walletId: 'wallet-1', size: 10, sort: 'asset,asc' }],
      ['all', 0, { walletId: 'wallet-1', size: 10, sort: 'asset,desc' }],
    ])
    expect(headerCell(wrapper, 'Ativo').get('[data-testid="sort-icon"]').classes()).toContain(
      'sort-icon-active',
    )
  })

  it('keeps the chosen sort when paging', async () => {
    const { wrapper, holdingsListStore } = await mountView(detailOf())
    await headerCell(wrapper, 'Valor atual').trigger('click')
    vi.mocked(holdingsListStore.loadKind).mockClear()

    wrapper.findComponent(HoldingsTable).vm.$emit('page-change', 2)

    expect(holdingsListStore.loadKind).toHaveBeenCalledWith('all', 2, {
      walletId: 'wallet-1',
      size: 10,
      sort: 'current,asc',
    })
  })

  it('keeps the chosen sort when a purchase is added or a holding is relocated', async () => {
    const { wrapper, holdingsListStore } = await mountView(detailOf())
    await headerCell(wrapper, 'Ativo').trigger('click')
    vi.mocked(holdingsListStore.loadKind).mockClear()

    wrapper.findComponent(HoldingsTable).vm.$emit('position-added')
    wrapper.findComponent(HoldingsTable).vm.$emit('relocated')
    await flushPromises()

    expect(holdingsListStore.loadKind).toHaveBeenCalledExactlyOnceWith('all', 0, {
      walletId: 'wallet-1',
      size: 10,
      sort: 'asset,asc',
    })
    expect(holdingsListStore.loadIfStale).toHaveBeenCalledTimes(2)
  })

  it('closes the holding drawer when the sort changes', async () => {
    const { wrapper } = await mountView(detailOf())
    await wrapper.find('[data-testid="holding-row"]').trigger('click')
    await flushPromises()

    await headerCell(wrapper, 'Preço atual').trigger('click')
    await flushPromises()

    expect(document.body.querySelector('[data-testid="holding-drawer"]')).toBeNull()
  })

  it('ignores a sort key it does not know', async () => {
    const { wrapper, holdingsListStore } = await mountView(detailOf())
    vi.mocked(holdingsListStore.loadKind).mockClear()

    wrapper.findComponent(HoldingsTable).vm.$emit('sort', 'colour')

    expect(holdingsListStore.loadKind).not.toHaveBeenCalled()
  })

  it('shows the wallet header figures', async () => {
    const { wrapper } = await mountView(detailOf())

    expect(wrapper.text()).toContain('Detail Wallet')
    expect(wrapper.text()).toContain('BRL')
    expect(wrapper.text()).toContain('4.750,00')
    expect(wrapper.text()).toContain('4.500,00')
  })

  it('shows an empty state instead of a chart when there is no snapshot history', async () => {
    const { wrapper } = await mountView(detailOf({ series: [] }))

    expect(wrapper.text()).toContain('Ainda sem histórico')
  })

  it('renders the chart once a snapshot series exists', async () => {
    const { wrapper } = await mountView(
      detailOf({
        series: [
          {
            snapshotDate: '2026-09-19',
            currentValue: 4750,
            totalInvested: 4500,
            gain: 250,
            gainPct: 5.5,
          },
        ],
        dayChange: 0,
      }),
    )

    expect(wrapper.text()).not.toContain('Ainda sem histórico')
    expect(wrapper.find('canvas').exists()).toBe(true)
  })

  it('shows the largest position share in its highlight cell, with no separate warning banner', async () => {
    const { wrapper } = await mountView(
      detailOf({ largestHoldingName: 'Petrobras', largestHoldingShare: 81.05 }),
    )

    const warnings = wrapper
      .findAllComponents({ name: 'BMessage' })
      .filter((message) => message.props('type') === 'is-warning')
    expect(warnings).toHaveLength(0)
    expect(wrapper.find('[data-testid="highlight-largest"]').text()).toContain('81,05%')
  })

  it('shows a dash in each highlight cell that has no data', async () => {
    const { wrapper } = await mountView(detailOf())

    for (const testId of ['highlight-best', 'highlight-worst', 'highlight-largest']) {
      expect(wrapper.find(`[data-testid="${testId}"]`).text()).toContain('—')
    }
  })

  it('lists the wallet holdings and opens a row in the holding drawer', async () => {
    const { wrapper } = await mountView(detailOf())

    expect(wrapper.text()).toContain('PETR4')

    await wrapper.find('[data-testid="holding-row"]').trigger('click')
    await flushPromises()

    expect(document.body.querySelector('[data-testid="holding-drawer"]')).not.toBeNull()
    expect(wrapper.find('[data-testid="holding-row"]').classes()).toContain('is-current')
  })

  it('closes the holding drawer when the wallet reloads', async () => {
    const { wrapper, router } = await mountView(detailOf())
    await wrapper.find('[data-testid="holding-row"]').trigger('click')
    await flushPromises()

    await router.push('/wallets/wallet-2')
    await flushPromises()

    expect(document.body.querySelector('[data-testid="holding-drawer"]')).toBeNull()
  })

  it('keeps the drawer when a reload empties the list but its holding is still there', async () => {
    vi.mocked(holdingsApi.findAll).mockResolvedValue(pagedResponse([mockRow], { size: 2000 }))
    const { wrapper, holdingsListStore } = await mountView(detailOf())
    await wrapper.find('[data-testid="holding-row"]').trigger('click')
    await flushPromises()

    holdingsListStore.rows = []
    await flushPromises()

    expect(document.body.querySelector('[data-testid="holding-drawer"]')).not.toBeNull()
    expect(wrapper.text()).not.toContain('Adicione um investimento para começar')
    wrapper.unmount()
  })

  it('swaps a frozen holding square for the snowflake badge and dims its row in the investments table', async () => {
    const { wrapper } = await mountView(detailOf(), [
      { ...mockRow, frozen: true },
      { ...mockRow, id: 'holding-2', ticker: 'VALE3' },
    ])

    const frozenRow = holdingRowOf(wrapper, 'PETR4')
    const activeRow = holdingRowOf(wrapper, 'VALE3')
    const badge = frozenRow.find('[data-testid="frozen-tag"]')
    expect(badge.attributes('title')).toBe('Congelado')
    expect(badge.attributes('aria-label')).toBe('Congelado')
    expect(badge.find('.mdi-snowflake').exists()).toBe(true)
    expect(frozenRow.find('[data-testid="ticker-badge"]').exists()).toBe(false)
    expect(frozenRow.get('[data-testid="frozen-tag"]').classes()).toContain('ticker-badge')
    expect(frozenRow.find('[data-testid="open-holding"]').text()).toBe('PETR4')
    expect(frozenRow.text()).not.toContain('Congelado')
    expect(frozenRow.classes()).toContain('is-frozen')
    expect(activeRow.find('[data-testid="frozen-tag"]').exists()).toBe(false)
    expect(activeRow.find('[data-testid="ticker-badge"]').exists()).toBe(true)
    expect(activeRow.classes()).not.toContain('is-frozen')
  })

  it('swaps a frozen fund square for the snowflake badge too', async () => {
    const { wrapper } = await mountView(detailOf(), [
      { ...mockRow, kind: 'FUNDS', ticker: 'Tesouro Selic', name: '', frozen: true },
    ])

    const row = wrapper.find('[data-testid="holding-row"]')
    expect(row.find('[data-testid="frozen-tag"]').attributes('title')).toBe('Congelado')
    expect(row.find('[data-testid="ticker-badge"]').exists()).toBe(false)
    expect(row.get('[data-testid="frozen-tag"]').classes()).toContain('ticker-badge')
    expect(row.text()).not.toContain('Congelado')
    expect(row.classes()).toContain('is-frozen')
  })

  it('shows an empty state when the wallet has no investments', async () => {
    const { wrapper } = await mountView(detailOf(), [])

    expect(wrapper.text()).toContain('Nenhum investimento nesta carteira')
    expect(wrapper.find('table[data-testid="data-table"]').exists()).toBe(false)
  })

  it('says the wallet was not found, leads back to the wallets and requests nothing else', async () => {
    const { wrapper, router, walletDetailStore, walletLedgerStore } = await mountView(null)
    vi.mocked(walletLedgerStore.load).mockClear()
    vi.mocked(holdingsApi.findAllForReport).mockClear()

    walletDetailStore.loaded = true
    await router.push('/wallets/wallet-2')
    await flushPromises()

    expect(wrapper.text()).toContain('Carteira não encontrada')
    expect(walletLedgerStore.load).not.toHaveBeenCalled()
    expect(holdingsApi.findAllForReport).not.toHaveBeenCalled()

    await buttonByText(wrapper, 'Carteiras').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.name).toBe('wallets')
  })

  it('reloads only the wallet itself while it is unknown', async () => {
    const { walletDetailStore, holdingsListStore } = await mountView(null)
    walletDetailStore.loaded = true
    vi.mocked(holdingsApi.findAllForReport).mockClear()

    invalidatePortfolio()
    await flushPromises()

    expect(walletDetailStore.loadIfStale).toHaveBeenCalled()
    expect(holdingsListStore.loadIfStale).not.toHaveBeenCalled()
    expect(holdingsApi.findAllForReport).not.toHaveBeenCalled()
  })

  it('goes back to the wallets list', async () => {
    const { wrapper, router } = await mountView(detailOf())

    await buttonByText(wrapper, 'Carteiras').trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('wallets')
  })

  it('offers a rename button beside the wallet name', async () => {
    const { wrapper } = await mountView(detailOf())

    expect(wrapper.find('button[aria-label="Renomear carteira"]').exists()).toBe(true)
  })

  it('jumps to the holdings list filtered by this wallet', async () => {
    const { wrapper, router } = await mountView(detailOf())

    const item = wrapper
      .findAll('[data-testid="wallet-actions"] [role="listitem"]')
      .find((element) => element.text() === 'Ver investimentos')
    await item!.trigger('click')
    await flushPromises()

    expect(router.currentRoute.value.name).toBe('investments')
    expect(router.currentRoute.value.query).toEqual({ filter: 'STOCKS', walletId: 'wallet-1' })
  })

  it('groups the wallet actions under one Ações dropdown instead of separate buttons', async () => {
    const { wrapper } = await mountView(detailOf(), [mockRow], true, true)

    const actions = wrapper.find('[data-testid="wallet-actions"]')
    expect(actions.find('button').text()).toBe('Ações')
    expect(actions.findAll('[role="listitem"]').map((item) => item.text())).toEqual([
      'Ver investimentos',
      'Mover',
      'Reinvestir',
      'Remover',
    ])
    expect(wrapper.findAll('button').some((button) => button.text() === 'Mover')).toBe(false)
  })

  it('shows a wallet name containing markup literally in the remove confirmation', async () => {
    const markupName = '<img src=x onerror=alert(1)>'
    const { wrapper } = await mountView(detailOf({ name: markupName }))

    await wrapper.find('[data-testid="wallet-remove"]').trigger('click')
    await flushPromises()

    expectDialogShowsLiterally(markupName)
  })

  it('hides the remove action from a non-admin', async () => {
    const { wrapper } = await mountView(detailOf(), [mockRow], true, false)

    expect(wrapper.find('[data-testid="wallet-remove"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="wallet-reinvest"]').exists()).toBe(true)
  })

  it('opens the reinvest modal from the Ações dropdown with a source picker', async () => {
    vi.mocked(holdingsApi.findAll).mockResolvedValue(pagedResponse([mockRow], { size: 500 }))
    const { wrapper } = await mountView(detailOf())

    await wrapper.find('[data-testid="wallet-reinvest"]').trigger('click')
    await flushPromises()
    await flushPromises()

    const source = control(wrapper, 'reinvest-source')
    expect(source.get('option[disabled]').text()).toBe('Selecione o investimento')
    expect((source.element as HTMLSelectElement).selectedOptions[0].disabled).toBe(true)
    expect(holdingsApi.findAll).toHaveBeenCalledWith({ size: 500 })
  })

  it('reloads the wallet after a reinvestment so a fully reinvested holding drops out', async () => {
    const reinvestedWholeRow: HoldingRow = { ...mockRow, id: 'holding-2', ticker: 'VALE3' }
    vi.mocked(holdingsApi.findAll).mockImplementation(async (params) => {
      const content = params.walletId ? [mockRow] : [mockRow, reinvestedWholeRow]
      return pagedResponse(content, { size: 500 })
    })
    const { wrapper, walletDetailStore, holdingsListStore } = await mountView(detailOf())
    const walletsStore = useWalletsStore()
    const reinvestmentsStore = useReinvestmentsStore()
    vi.mocked(reinvestmentsStore.reinvest).mockResolvedValue(undefined)
    vi.mocked(holdingsListStore.loadKind).mockClear()
    vi.mocked(walletDetailStore.load).mockClear()

    await wrapper.find('[data-testid="wallet-reinvest"]').trigger('click')
    await flushPromises()
    await flushPromises()
    await control(wrapper, 'reinvest-source').setValue('holding-1')
    await control(wrapper, 'reinvest-destination').setValue('holding-2')
    await control(wrapper, 'reinvest-quantity').setValue('100')
    await wrapper.find('[data-testid="modal-submit"]').trigger('click')
    await flushPromises()

    expect(reinvestmentsStore.reinvest).toHaveBeenCalledTimes(1)
    expect(holdingsListStore.loadIfStale).toHaveBeenCalled()
    expect(walletDetailStore.loadIfStale).toHaveBeenCalled()
    expect(walletsStore.invalidate).toHaveBeenCalled()
    expect(wrapper.text()).not.toContain('Venda parte ou toda a posição e reinvista')
  })

  it('opens the transfer from the header and reloads the wallet once it is recorded', async () => {
    const { wrapper, walletDetailStore } = await mountView(detailOf({ cash: 300 }))
    vi.mocked(walletDetailStore.load).mockClear()

    await wrapper.get('[data-testid="wallet-transfer-cash"]').trigger('click')
    await flushPromises()
    const modal = wrapper.findComponent(TransferCashModal)
    expect(modal.props()).toMatchObject({ walletId: 'wallet-1', currency: 'BRL', cash: 300 })

    modal.vm.$emit('transferred')
    modal.vm.$emit('close')
    await flushPromises()

    expect(walletDetailStore.invalidate).toHaveBeenCalled()
    expect(walletDetailStore.loadIfStale).toHaveBeenCalled()
    expect(wrapper.findComponent(TransferCashModal).exists()).toBe(false)
  })

  it('pins the cash row in the investments table and opens both dialogs from it', async () => {
    const { wrapper, walletDetailStore } = await mountView(detailOf({ cash: 300 }))
    vi.mocked(walletDetailStore.load).mockClear()

    expect(wrapper.get('[data-testid="cash-row-value"]').text()).toBe('R$ 300,00')
    await wrapper.get('[data-testid="cash-row-transfer"]').trigger('click')
    await flushPromises()
    expect(wrapper.findComponent(TransferCashModal).exists()).toBe(true)

    await wrapper.get('[data-testid="cash-row-withdraw"]').trigger('click')
    await flushPromises()
    const modal = wrapper.findComponent(WithdrawCashModal)
    modal.vm.$emit('withdrawn')
    modal.vm.$emit('close')
    await flushPromises()

    expect(walletDetailStore.invalidate).toHaveBeenCalled()
    expect(walletDetailStore.loadIfStale).toHaveBeenCalled()
    expect(wrapper.findComponent(WithdrawCashModal).exists()).toBe(false)
  })

  it('opens the bank withdrawal from the header', async () => {
    const { wrapper } = await mountView(detailOf({ cash: 300 }))

    await wrapper.get('[data-testid="wallet-withdraw-cash"]').trigger('click')
    await flushPromises()

    expect(wrapper.findComponent(WithdrawCashModal).props('walletName')).toBe('Detail Wallet')
  })

  it('renders best, worst and largest position as a three-cell strip inside the header card', async () => {
    const { wrapper } = await mountView(
      detailOf({
        bestPerformer: {
          id: 'h1',
          name: 'Itau',
          ticker: 'ITUB4',
          kind: 'STOCKS',
          gain: 3475,
          gainPct: 39.71,
        },
        worstPerformer: {
          id: 'h2',
          name: 'TRX',
          ticker: 'TRXF11',
          kind: 'FUNDS',
          gain: -110,
          gainPct: -11.22,
        },
        largestHoldingName: 'Petrobras',
        largestHoldingShare: 41.1,
      }),
    )

    const strip = wrapper.find('[data-testid="highlight-strip"]')
    expect(wrapper.findAllComponents(WalletHighlightCard)).toHaveLength(3)
    expect(strip.text()).toContain('Melhor desempenho')
    expect(strip.text()).toContain('Pior desempenho')
    expect(strip.text()).toContain('Maior posição')

    const best = wrapper.find('[data-testid="highlight-best"]')
    expect(best.text()).toContain('ITUB4')
    const bestValue = best.get('[data-testid="highlight-value"]')
    expect(bestValue.classes()).toContain('gl-up')
    expect(bestValue.text()).toBe('+39,71%')
    const worst = wrapper.find('[data-testid="highlight-worst"]')
    expect(worst.text()).toContain('TRXF11')
    const worstValue = worst.get('[data-testid="highlight-value"]')
    expect(worstValue.classes()).toContain('gl-down')
    expect(worstValue.text()).toBe('−11,22%')
    expect(wrapper.find('[data-testid="highlight-largest"]').text()).toContain('41,10%')
  })

  it('keeps every card free of the bottom margin that Bulma adds, so the page gap sets the spacing', async () => {
    const { wrapper } = await mountView(detailOf())

    const cards = wrapper.findAllComponents(Card)
    expect(cards.length).toBeGreaterThanOrEqual(4)
    expect(cards.every((card) => card.classes().includes('mb-0'))).toBe(true)
  })

  describe('loading overlays', () => {
    const ledgerEntry: WalletLedgerEntry = {
      id: 'move-out',
      date: '2026-09-20',
      type: 'MOVE_OUT',
      kind: 'STOCKS',
      holdingId: 'holding-2',
      holdingName: 'Vale',
      ticker: 'VALE3',
      quantity: 10,
      amount: null,
      profit: null,
      counterpartName: 'Outra carteira',
      originalAmount: null,
      originalCurrency: null,
      rate: null,
      cashUsed: null,
      newMoney: null,
      cashBalance: 0,
      incomeType: null,
      tax: null,
    }

    it('shows the page overlay only while the wallet detail is loading', async () => {
      const { wrapper, walletDetailStore } = await mountView(detailOf())

      expect(wrapper.find('.loading-overlay').exists()).toBe(false)

      walletDetailStore.loading = true
      await flushPromises()
      expect(wrapper.findAll('.loading-overlay')).toHaveLength(1)

      walletDetailStore.loading = false
      await flushPromises()
      expect(wrapper.find('.loading-overlay').exists()).toBe(false)
    })

    it('shows the ledger overlay only while the ledger is loading', async () => {
      const { wrapper, walletLedgerStore } = await mountView(detailOf(), [mockRow], true, true, [
        ledgerEntry,
      ])

      expect(wrapper.find('[data-testid="wallet-ledger"] .loading-overlay').exists()).toBe(false)

      walletLedgerStore.loading = true
      await flushPromises()
      expect(wrapper.findAll('.loading-overlay')).toHaveLength(1)
      expect(wrapper.find('[data-testid="wallet-ledger"] .loading-overlay').exists()).toBe(true)

      walletLedgerStore.loading = false
      await flushPromises()
      expect(wrapper.find('.loading-overlay').exists()).toBe(false)
    })

    it('shows the investments table overlay only while the holdings are loading', async () => {
      const { wrapper, holdingsListStore } = await mountView(detailOf())

      expect(wrapper.find('[data-testid="wallet-tabs"] .loading-overlay').exists()).toBe(false)

      holdingsListStore.loading = true
      await flushPromises()
      expect(wrapper.findAll('.loading-overlay')).toHaveLength(1)
      expect(wrapper.find('[data-testid="wallet-tabs"] .loading-overlay').exists()).toBe(true)

      holdingsListStore.loading = false
      await flushPromises()
      expect(wrapper.find('.loading-overlay').exists()).toBe(false)
    })
  })

  it('shows nothing of the previous wallet and loads the next one when the address changes', async () => {
    const { wrapper, router, holdingsListStore, walletLedgerStore, walletDetailStore } =
      await mountView(detailOf())
    vi.mocked(holdingsListStore.loadKind).mockClear()
    vi.mocked(holdingsApi.findAllForReport).mockClear()
    await wrapper.find('[data-testid="wallet-move"]').trigger('click')

    await router.push('/wallets/wallet-2')
    await flushPromises()

    expect(holdingsListStore.reset).toHaveBeenCalled()
    expect(walletLedgerStore.reset).toHaveBeenCalled()
    expect(walletDetailStore.load).toHaveBeenLastCalledWith('wallet-2')
    expect(holdingsApi.findAllForReport).toHaveBeenCalledExactlyOnceWith(
      { walletId: 'wallet-2' },
      { inlineErrorStatuses: 'any' },
    )
    expect(holdingsListStore.loadKind).toHaveBeenCalledExactlyOnceWith(
      'all',
      0,
      expect.objectContaining({ walletId: 'wallet-2' }),
    )
    expect(wrapper.findComponent(MoveHoldingsModal).exists()).toBe(false)
  })

  it('asks for nothing when leaving for a page without a wallet', async () => {
    const { router, walletDetailStore } = await mountView(detailOf())
    vi.mocked(walletDetailStore.load).mockClear()

    await router.push('/investments')
    await flushPromises()

    expect(walletDetailStore.load).not.toHaveBeenCalled()
  })
})

describe('WalletDetailView load failure', () => {
  it('shows one error for the wallet and loads it again on retry', async () => {
    const { wrapper } = await mountView(null)
    const walletDetailStore = useWalletDetailStore()
    walletDetailStore.error = new Error('500')
    await flushPromises()
    vi.mocked(walletDetailStore.load).mockClear()

    expect(wrapper.findAll('[data-testid="load-error"]')).toHaveLength(1)
    await wrapper.get('[data-testid="load-error"] button').trigger('click')
    await flushPromises()

    expect(walletDetailStore.load).toHaveBeenCalledExactlyOnceWith('wallet-1')
  })

  it('shows the error in place of the investments table and retries it', async () => {
    const { wrapper } = await mountView(detailOf(), [])
    const holdingsListStore = useHoldingsListStore()
    holdingsListStore.error = new Error('500')
    holdingsListStore.loaded = false
    await flushPromises()

    expect(wrapper.text()).not.toContain('Adicione um investimento para começar')
    expect(wrapper.find('table[data-testid="data-table"]').exists()).toBe(false)
    await wrapper.get('[data-testid="load-error"] button').trigger('click')

    expect(holdingsListStore.loadIfStale).toHaveBeenCalled()
  })

  it('keeps the page and the drawer when a later reload fails, and retries only the detail', async () => {
    const { wrapper, walletDetailStore, holdingsListStore } = await mountView(detailOf())
    await wrapper.find('[data-testid="holding-row"]').trigger('click')
    await flushPromises()
    vi.mocked(walletDetailStore.load).mockClear()

    walletDetailStore.error = new Error('500')
    holdingsListStore.error = new Error('500')
    holdingsListStore.loaded = false
    await flushPromises()

    expect(wrapper.find('[data-testid="holding-row"]').exists()).toBe(true)
    expect(document.body.querySelector('[data-testid="holding-drawer"]')).not.toBeNull()
    await wrapper.get('[data-testid="load-error"] button').trigger('click')

    expect(walletDetailStore.loadIfStale).toHaveBeenCalledOnce()
    expect(walletDetailStore.load).not.toHaveBeenCalled()
    expect(document.body.querySelector('[data-testid="holding-drawer"]')).not.toBeNull()
    wrapper.unmount()
  })

  it('shows the error in place of the allocation chart and asks for the rows again', async () => {
    vi.mocked(holdingsApi.findAllForReport).mockRejectedValue(new Error('500'))
    const { wrapper } = await mountView(detailOf())
    await flushPromises()
    vi.mocked(holdingsApi.findAllForReport).mockClear()

    const card = wrapper.get('[data-testid="allocation-card"]')
    await card.get('[data-testid="load-error"] button').trigger('click')

    expect(holdingsApi.findAllForReport).toHaveBeenCalledExactlyOnceWith(
      { walletId: 'wallet-1' },
      { inlineErrorStatuses: 'any' },
    )
    vi.mocked(holdingsApi.findAllForReport).mockResolvedValue([])
  })
})

describe('WalletDetailView on a phone', () => {
  it('sorts from the menu, without the wallet key, and reverses the active one', async () => {
    setPhoneViewport(true)
    const { wrapper, holdingsListStore } = await mountView(detailOf())
    vi.mocked(holdingsListStore.loadKind).mockClear()

    expect(wrapper.find('[data-testid="sort-wallet"]').exists()).toBe(false)
    await wrapper.get('[data-testid="sort-gainPct"]').trigger('click')

    expect(holdingsListStore.loadKind).toHaveBeenCalledExactlyOnceWith('all', 0, {
      walletId: 'wallet-1',
      size: 10,
      sort: 'gainPct,asc',
    })
  })
})
