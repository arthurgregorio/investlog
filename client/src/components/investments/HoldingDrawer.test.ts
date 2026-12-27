import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createTestingPinia } from '@pinia/testing'
import HoldingDrawer from './HoldingDrawer.vue'
import { holdingsApi } from '@/api/holdings'
import { resultsApi } from '@/api/results'
import { useAuthStore } from '@/stores/auth'
import { incomeApi } from '@/api/income'
import { useCurrencyStore } from '@/stores/currency'
import { useOverviewStore } from '@/stores/overview'
import { useReinvestmentsStore } from '@/stores/reinvestments'
import { useWalletsStore } from '@/stores/wallets'
import { stubIntersectionObserver } from '@/test/intersectionObserver'
import type {
  ContributionDetail,
  CryptoHoldingDetail,
  LotDetail,
  FundHoldingDetail,
  HoldingDetail,
  HoldingLedgerEntry,
  HoldingRow,
  StockHoldingDetail,
} from '@/types'
import { holdingRow } from '@/test/holdingRowFixture'
import { pagedResponse } from '@/test/pagedResponseFixture'
import { walletResponse } from '@/test/walletResponseFixture'
import { fieldByLabel } from '@/test/queries'

vi.mock('@/api/holdings', () => ({
  holdingsApi: {
    findAll: vi.fn(),
    getStockHolding: vi.fn(),
    getCryptoHolding: vi.fn(),
    getFundHolding: vi.fn(),
    getStockLedger: vi.fn(),
    getCryptoLedger: vi.fn(),
    getFundLedger: vi.fn(),
    addStockLot: vi.fn(),
    addCryptoLot: vi.fn(),
    addContribution: vi.fn(),
    updateStockHolding: vi.fn(),
    updateCryptoHolding: vi.fn(),
    updateFundHolding: vi.fn(),
    updateHoldingDetails: vi.fn(),
    getIssuers: vi.fn().mockResolvedValue([]),
    deleteStockHolding: vi.fn(),
    deleteCryptoHolding: vi.fn(),
    deleteFundHolding: vi.fn(),
    deleteStockLot: vi.fn(),
    deleteCryptoLot: vi.fn(),
    deleteFundContribution: vi.fn(),
    updateStockLot: vi.fn(),
    updateCryptoLot: vi.fn(),
    updateFundContribution: vi.fn(),
  },
}))

vi.mock('@/api/results', () => ({
  resultsApi: {
    withdrawFromStockHolding: vi.fn(),
    withdrawFromCryptoHolding: vi.fn(),
    withdrawFromFundHolding: vi.fn(),
    deleteStockWithdrawal: vi.fn(),
    deleteCryptoWithdrawal: vi.fn(),
    deleteFundWithdrawal: vi.fn(),
  },
}))

vi.mock('@/api/income', () => ({
  incomeApi: { create: vi.fn(), update: vi.fn(), remove: vi.fn() },
}))

vi.mock('@/api/reinvestments', () => ({
  reinvestmentsApi: { findAll: vi.fn(), reinvest: vi.fn() },
}))
vi.mock('@/api/walletMoves', () => ({ walletMovesApi: { findAll: vi.fn(), move: vi.fn() } }))
vi.mock('@/api/wallets', () => ({ walletsApi: { findAll: vi.fn() } }))

const stockRow = holdingRow({
  name: 'Petróleo Brasileiro',
  typeLabel: 'Ação PN',
  walletName: 'Carteira B3',
  quantity: 200,
  costBasis: 5652,
  currentPrice: 34.8,
  currentValue: 6960,
  gain: 1308,
  gainPct: 23.1,
})

const cryptoRow = holdingRow({
  id: 'holding-3',
  kind: 'CRYPTO',
  name: 'Bitcoin',
  ticker: 'BTC',
  typeLabel: null,
  walletId: 'wallet-3',
  walletName: 'Carteira Cripto',
  quantity: 0.5,
  costBasis: 100000,
  currentPrice: 180000,
  currentValue: 90000,
  gain: -10000,
  gainPct: -10,
})

const fundRow = holdingRow({
  id: 'holding-2',
  kind: 'FUNDS',
  name: 'Tesouro IPCA+',
  ticker: null,
  typeLabel: 'Renda Fixa',
  walletId: 'wallet-2',
  walletName: 'Carteira Fundos',
  quantity: null,
  costBasis: 3000,
  currentPrice: null,
  currentValue: 3000,
})

function purchaseOf(overrides: Partial<HoldingLedgerEntry> = {}): HoldingLedgerEntry {
  return {
    id: 'lot-1',
    type: 'PURCHASE',
    date: '2026-01-12',
    quantity: 300,
    unitPrice: 25.1,
    grossAmount: null,
    fees: null,
    taxes: null,
    netAmount: 7530,
    profit: null,
    incomeType: null,
    ...overrides,
  }
}

function withdrawalOf(overrides: Partial<HoldingLedgerEntry> = {}): HoldingLedgerEntry {
  return {
    id: 'w-1',
    type: 'WITHDRAWAL',
    date: '2026-05-10',
    quantity: 150,
    unitPrice: 30.5,
    grossAmount: 4575,
    fees: 10,
    taxes: 120,
    netAmount: 4445,
    profit: 206,
    incomeType: null,
    ...overrides,
  }
}

function stockHistory(
  latest: Partial<HoldingLedgerEntry> = {},
  earlier: Partial<HoldingLedgerEntry> = {},
) {
  return [
    withdrawalOf({
      id: 'w-2',
      date: '2026-06-18',
      unitPrice: 32.1,
      grossAmount: 4815,
      taxes: 126,
      netAmount: 4679,
      profit: 440,
      ...latest,
    }),
    withdrawalOf(earlier),
    purchaseOf({ id: 'lot-2', date: '2026-03-03', quantity: 200, unitPrice: 33, netAmount: 6600 }),
    purchaseOf(),
  ]
}

const cryptoPurchase = purchaseOf({
  id: 'lot-9',
  date: '2026-02-01',
  quantity: 0.5,
  unitPrice: 200000,
  netAmount: 100000,
})

const fundPurchase = purchaseOf({
  id: 'c-1',
  date: '2026-01-10',
  quantity: null,
  unitPrice: null,
  netAmount: 4000,
})

const fundRedemption = withdrawalOf({
  id: 'fw-1',
  quantity: null,
  unitPrice: null,
  grossAmount: 1000,
  fees: 5,
  taxes: 10,
  netAmount: 985,
  profit: -15,
})

function sliceOf(content: HoldingLedgerEntry[], last = true) {
  return { content, number: 0, last }
}

function stockDetailWithWithdrawals(): StockHoldingDetail {
  return {
    ...stockDetailWithoutWithdrawals(),
    movementCount: 4,
    realizedProfit: 646,
  }
}

function stockDetailWithoutWithdrawals(): StockHoldingDetail {
  return {
    id: 'holding-1',
    walletId: 'wallet-1',
    typeId: 'type-1',
    typeName: 'Ação PN',
    segmentId: null,
    segmentName: null,
    ticker: 'PETR4',
    name: 'Petróleo Brasileiro',
    currentPrice: 34.8,
    frozen: false,
    movementCount: 1,
    firstPurchaseDate: '2026-01-12',
    realizedProfit: null,
    incomeTotal: null,
    lastIncomeType: null,
  }
}

function cryptoDetail(): CryptoHoldingDetail {
  return {
    id: 'holding-3',
    walletId: 'wallet-3',
    typeId: null,
    typeName: null,
    segmentId: null,
    segmentName: null,
    ticker: 'BTC',
    name: 'Bitcoin',
    currentPrice: 180000,
    frozen: false,
    movementCount: 1,
    firstPurchaseDate: '2026-02-01',
    realizedProfit: null,
  }
}

function fundDetail(overrides: Partial<FundHoldingDetail> = {}): FundHoldingDetail {
  return {
    id: 'holding-2',
    maturityDate: null,
    daysToMaturity: null,
    walletId: 'wallet-2',
    typeId: 'type-2',
    typeName: 'Renda Fixa',
    segmentId: null,
    segmentName: null,
    name: 'Tesouro IPCA+',
    currentValue: 3000,
    administrationFeeRate: null,
    performanceFeeRate: null,
    frozen: false,
    movementCount: 2,
    firstPurchaseDate: '2026-01-10',
    realizedProfit: -15,
    ...overrides,
  }
}

const newLot: LotDetail = { id: 'lot-new', lotDate: '2026-03-15', quantity: 10, price: 30 }

const newContribution: ContributionDetail = {
  id: 'contribution-new',
  contributionDate: '2026-03-15',
  amount: 500,
}

type ApiMock = ReturnType<typeof vi.fn>

interface KindCase {
  label: string
  row: HoldingRow
  detail: () => HoldingDetail
  getHolding: ApiMock
  getLedger: ApiMock
  entries: HoldingLedgerEntry[]
  purchase: HoldingLedgerEntry
  updateHolding: ApiMock
  deleteHolding: ApiMock
  deleteEntry: ApiMock
  deleteWithdrawal: ApiMock
  updateEntry: ApiMock
  entryId: string
  dateField: 'lotDate' | 'contributionDate'
}

const kindCases: KindCase[] = [
  {
    label: 'stock',
    row: stockRow,
    detail: stockDetailWithoutWithdrawals,
    getHolding: vi.mocked(holdingsApi.getStockHolding),
    getLedger: vi.mocked(holdingsApi.getStockLedger),
    entries: [purchaseOf()],
    purchase: purchaseOf(),
    updateHolding: vi.mocked(holdingsApi.updateStockHolding),
    deleteHolding: vi.mocked(holdingsApi.deleteStockHolding),
    deleteEntry: vi.mocked(holdingsApi.deleteStockLot),
    deleteWithdrawal: vi.mocked(resultsApi.deleteStockWithdrawal),
    updateEntry: vi.mocked(holdingsApi.updateStockLot),
    entryId: 'lot-1',
    dateField: 'lotDate',
  },
  {
    label: 'crypto',
    row: cryptoRow,
    detail: cryptoDetail,
    getHolding: vi.mocked(holdingsApi.getCryptoHolding),
    getLedger: vi.mocked(holdingsApi.getCryptoLedger),
    entries: [cryptoPurchase],
    purchase: cryptoPurchase,
    updateHolding: vi.mocked(holdingsApi.updateCryptoHolding),
    deleteHolding: vi.mocked(holdingsApi.deleteCryptoHolding),
    deleteEntry: vi.mocked(holdingsApi.deleteCryptoLot),
    deleteWithdrawal: vi.mocked(resultsApi.deleteCryptoWithdrawal),
    updateEntry: vi.mocked(holdingsApi.updateCryptoLot),
    entryId: 'lot-9',
    dateField: 'lotDate',
  },
  {
    label: 'fund',
    row: fundRow,
    detail: fundDetail,
    getHolding: vi.mocked(holdingsApi.getFundHolding),
    getLedger: vi.mocked(holdingsApi.getFundLedger),
    entries: [fundRedemption, fundPurchase],
    purchase: fundPurchase,
    updateHolding: vi.mocked(holdingsApi.updateFundHolding),
    deleteHolding: vi.mocked(holdingsApi.deleteFundHolding),
    deleteEntry: vi.mocked(holdingsApi.deleteFundContribution),
    deleteWithdrawal: vi.mocked(resultsApi.deleteFundWithdrawal),
    updateEntry: vi.mocked(holdingsApi.updateFundContribution),
    entryId: 'c-1',
    dateField: 'contributionDate',
  },
]

let activeWrapper: VueWrapper | undefined

interface DrawerOptions {
  isAdmin?: boolean
  convertToDisplayCurrency?: boolean
  conversionRate?: number
  entries?: HoldingLedgerEntry[]
}

function mountDrawer(row: HoldingRow, options: DrawerOptions = {}) {
  const pinia = createTestingPinia()
  const currencyStore = useCurrencyStore()
  vi.mocked(currencyStore.convert).mockImplementation(
    (amount: number) => amount * (options.conversionRate ?? 1),
  )
  currencyStore.displayCurrency = 'BRL'
  const wrapper = mount(HoldingDrawer, {
    props: { row, convertToDisplayCurrency: options.convertToDisplayCurrency ?? true },
    global: { plugins: [pinia], config: { errorHandler: () => undefined } },
    attachTo: document.body,
  })
  activeWrapper = wrapper
  useAuthStore().session = {
    name: 'Admin',
    email: 'admin@admin.com',
    role: options.isAdmin === false ? 'USER' : 'ADMIN',
    status: 'APPROVED',
    authProvider: 'LOCAL',
    demoModeEnabled: false,
  }
  return wrapper
}

async function mountLoadedDrawer(
  row: HoldingRow,
  detail: HoldingDetail,
  options: DrawerOptions = {},
) {
  for (const kindCase of kindCases) {
    if (kindCase.row.kind !== row.kind) continue
    kindCase.getHolding.mockResolvedValue(detail)
    if (options.entries) kindCase.getLedger.mockResolvedValue(sliceOf(options.entries))
  }
  const wrapper = mountDrawer(row, options)
  await flushPromises()
  return wrapper
}

function mountHistoryDrawer(options: DrawerOptions = {}) {
  return mountLoadedDrawer(stockRow, stockDetailWithWithdrawals(), {
    entries: stockHistory(),
    ...options,
  })
}

function ledgerItems(wrapper: VueWrapper) {
  return wrapper.findAll('[data-testid="ledger-item"]')
}

function ledgerItemWith(wrapper: VueWrapper, text: string) {
  const matches = ledgerItems(wrapper).filter((item) => item.text().includes(text))
  if (matches.length !== 1) {
    throw new Error(`Expected one movement reading "${text}", found ${matches.length}`)
  }
  return matches[0]!
}

function onlyLedgerItem(wrapper: VueWrapper) {
  return wrapper.find('[data-testid="ledger-item"]')
}

function purchaseItem(wrapper: VueWrapper) {
  return ledgerItems(wrapper).find((item) => item.find('[data-testid="ledger-edit"]').exists())!
}

function deleteButton(item: ReturnType<typeof ledgerItems>[number]) {
  return item.find('[data-testid="ledger-delete"]')
}

function bodyButton(label: string) {
  return Array.from(document.body.querySelectorAll('button')).find(
    (button) => button.textContent?.trim() === label,
  ) as HTMLButtonElement | undefined
}

async function confirmDialog(label: string) {
  await flushPromises()
  bodyButton(label)?.dispatchEvent(new MouseEvent('click', { bubbles: true }))
  await flushPromises()
}

function actionLabels() {
  return Array.from(document.body.querySelectorAll('[role="listitem"]')).map(
    (item) => item.textContent?.trim() ?? '',
  )
}

async function chooseAction(label: string) {
  const item = Array.from(document.body.querySelectorAll('[role="listitem"]')).find(
    (candidate) => candidate.textContent?.trim() === label,
  )
  item?.dispatchEvent(new MouseEvent('click', { bubbles: true }))
  await flushPromises()
}

async function clickBuy(wrapper: VueWrapper) {
  await wrapper.get('[data-testid="holding-add-position"]').trigger('click')
  await flushPromises()
}

function withdrawLabel(row: HoldingRow) {
  return row.kind === 'FUNDS' ? 'Resgatar' : 'Vender / resgatar'
}

function stat(wrapper: VueWrapper, testId: string) {
  return wrapper.get(`[data-testid="${testId}"]`).text()
}

function control(wrapper: VueWrapper, testId: string) {
  const element = wrapper.find(`[data-testid="${testId}"]`)
  return ['INPUT', 'SELECT'].includes(element.element.tagName)
    ? element
    : element.find('input, select')
}

function modalButton(wrapper: VueWrapper, label: string) {
  return wrapper
    .findAll('[data-testid="modal-card"] button')
    .find((button) => button.text() === label)!
}

function modalNumberInputs(wrapper: VueWrapper) {
  return wrapper.findAll('[data-testid="modal-card"] input[inputmode]:not([inputmode="none"])')
}

function modalNumberInput(wrapper: VueWrapper) {
  return wrapper.get<HTMLInputElement>(
    '[data-testid="modal-card"] input[inputmode]:not([inputmode="none"])',
  )
}

function modalField(wrapper: VueWrapper, label: string) {
  return fieldByLabel(wrapper.find('[data-testid="modal-card"]'), label)
}

describe('HoldingDrawer', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(holdingsApi.findAll).mockResolvedValue(pagedResponse([stockRow], { size: 500 }))
    for (const kindCase of kindCases) {
      kindCase.getLedger.mockResolvedValue(sliceOf(kindCase.entries))
    }
  })

  afterEach(() => {
    activeWrapper?.unmount()
    activeWrapper = undefined
  })

  describe('sidebar', () => {
    it('opens as a right-hand overlay dialog labelled by the holding title', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      const sidebar = wrapper.getComponent({ name: 'BSidebar' })
      expect(sidebar.props('modelValue')).toBe(true)
      expect(sidebar.props('right')).toBe(true)
      expect(sidebar.props('overlay')).toBe(true)
      expect(sidebar.props('mobile')).toBe('fullwidth')
      const panel = wrapper.get('[data-testid="holding-drawer"]')
      expect(panel.attributes('role')).toBe('dialog')
      expect(panel.attributes('aria-modal')).toBe('true')
      const title = wrapper.get('h2[data-testid="drawer-title"]')
      expect(panel.attributes('aria-labelledby')).toBe(title.attributes('id'))
      expect(title.text()).toBe('PETR4')
    })

    it('moves focus to the close button when it opens', async () => {
      await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      expect(document.activeElement?.getAttribute('aria-label')).toBe('Fechar detalhe')
    })

    it('asks to close from the close button', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      await wrapper.get('[data-drawer-close]').trigger('click')

      expect(wrapper.emitted('close')).toHaveLength(1)
    })

    it('asks to close when Buefy closes the sidebar', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      wrapper.getComponent({ name: 'BSidebar' }).vm.$emit('close')

      expect(wrapper.emitted('close')).toHaveLength(1)
    })

    it('closes from a click on the backdrop but not from a click inside the panel', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      await wrapper.get('[data-testid="drawer-stats"]').trigger('click')
      expect(wrapper.emitted('close')).toBeUndefined()

      await wrapper.get('.sidebar-background').trigger('click')
      expect(wrapper.emitted('close')).toHaveLength(1)
    })

    it('lets Escape close it only while no modal is open over it', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())
      const sidebar = wrapper.getComponent({ name: 'BSidebar' })

      expect(sidebar.props('canCancel')).toEqual(['escape'])
      await clickBuy(wrapper)
      expect(sidebar.props('canCancel')).toEqual([])
      await modalButton(wrapper, 'Cancelar').trigger('click')
      await flushPromises()
      expect(sidebar.props('canCancel')).toEqual(['escape'])
    })
  })

  describe('header', () => {
    it('shows the ticker, the name, the type, the wallet and the segment of a stock', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, {
        ...stockDetailWithoutWithdrawals(),
        segmentName: 'Energia',
      })

      expect(wrapper.get('[data-testid="holding-subtitle"]').text()).toBe('Petróleo Brasileiro')
      expect(wrapper.get('[data-testid="drawer-type"]').text()).toBe('Ação PN')
      expect(wrapper.get('[data-testid="drawer-wallet"]').text()).toBe('Carteira B3')
      expect(wrapper.get('[data-testid="drawer-segment"]').text()).toBe('Energia')
    })

    it('keeps the header tags read-only', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      const tags = ['drawer-type', 'drawer-wallet', 'drawer-segment'].map((testId) =>
        wrapper.get(`[data-testid="${testId}"]`),
      )
      expect(tags.map((tag) => tag.element.tagName)).toEqual(['SPAN', 'SPAN', 'SPAN'])
      expect(tags.some((tag) => tag.find('.icon').exists())).toBe(false)
    })

    it('falls back to the row segment, then to Sem segmento', async () => {
      const labelled = await mountLoadedDrawer(
        { ...stockRow, segmentLabel: 'Financeiro' },
        stockDetailWithoutWithdrawals(),
      )
      expect(labelled.get('[data-testid="drawer-segment"]').text()).toBe('Financeiro')
      labelled.unmount()

      const unlabelled = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())
      expect(unlabelled.get('[data-testid="drawer-segment"]').text()).toBe('Sem segmento')
    })

    it('shows the current value, the result and the current price', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      expect(wrapper.get('[data-testid="drawer-value"]').text()).toBe('R$ 6.960,00')
      expect(wrapper.get('[data-testid="drawer-gain"]').text()).toContain('+R$ 1.308,00')
      expect(wrapper.get('[data-testid="drawer-gain"]').text()).toContain('+23,10%')
      expect(wrapper.get('[data-testid="drawer-price"]').text()).toBe('R$ 34,80')
    })

    it('shows dashes for a missing value and price', async () => {
      const wrapper = await mountLoadedDrawer(
        { ...stockRow, currentValue: null, currentPrice: null, gain: null, gainPct: null },
        stockDetailWithoutWithdrawals(),
      )

      expect(wrapper.get('[data-testid="drawer-value"]').text()).toBe('—')
      expect(wrapper.get('[data-testid="drawer-price"]').text()).toBe('—')
    })

    it('shows a fund by name, with its segment and no current price', async () => {
      const wrapper = await mountLoadedDrawer(fundRow, {
        ...fundDetail(),
        segmentName: 'Renda fixa pública',
      })

      expect(wrapper.get('h2[data-testid="drawer-title"]').text()).toBe('Tesouro IPCA+')
      expect(wrapper.get('[data-testid="holding-subtitle"]').text()).toBe('Fundo de investimento')
      expect(wrapper.get('[data-testid="drawer-segment"]').text()).toBe('Renda fixa pública')
      expect(wrapper.find('[data-testid="drawer-price"]').exists()).toBe(false)
    })

    it('shows the type and the segment of a crypto holding, with Sem segmento as the fallback', async () => {
      const typedRow = { ...cryptoRow, typeLabel: 'Moeda' }
      const wrapper = await mountLoadedDrawer(typedRow, {
        ...cryptoDetail(),
        typeId: 'crypto-type-1',
        typeName: 'Moeda',
        segmentId: 'segment-1',
        segmentName: 'Camada 1',
      })

      expect(wrapper.get('[data-testid="drawer-type"]').text()).toBe('Moeda')
      expect(wrapper.get('[data-testid="drawer-segment"]').text()).toBe('Camada 1')
      wrapper.unmount()

      const untyped = await mountLoadedDrawer(cryptoRow, cryptoDetail())
      expect(untyped.get('[data-testid="drawer-type"]').text()).toBe('Cripto')
      expect(untyped.get('[data-testid="drawer-segment"]').text()).toBe('Sem segmento')
    })

    it('keeps the wallet currency when it is not asked to convert', async () => {
      const wrapper = mountDrawer(
        { ...stockRow, walletCurrency: 'USD' },
        { convertToDisplayCurrency: false },
      )
      vi.mocked(holdingsApi.getStockHolding).mockResolvedValue(stockDetailWithoutWithdrawals())
      await flushPromises()

      expect(wrapper.get('[data-testid="drawer-value"]').text()).toBe('US$ 6.960,00')
      expect(useCurrencyStore().convert).not.toHaveBeenCalledWith(6960, 'USD')
    })

    it('converts the header figures into the display currency when asked to', async () => {
      vi.mocked(holdingsApi.getStockHolding).mockResolvedValue(stockDetailWithoutWithdrawals())
      const wrapper = mountDrawer({ ...stockRow, walletCurrency: 'USD' }, { conversionRate: 5 })
      await flushPromises()

      expect(wrapper.get('[data-testid="drawer-price"]').text()).toBe('R$ 174,00')
      expect(wrapper.get('[data-testid="drawer-value"]').text()).toBe('R$ 34.800,00')
      expect(wrapper.get('[data-testid="drawer-gain"]').text()).toContain('+R$ 6.540,00')
    })
  })

  describe('lazy detail fetch', () => {
    it.each(kindCases)(
      'fetches the $label holding once from its own endpoint using the row wallet and id',
      async ({ row, detail, getHolding }) => {
        getHolding.mockResolvedValue(detail())

        mountDrawer(row)
        await flushPromises()

        expect(getHolding).toHaveBeenCalledTimes(1)
        expect(getHolding).toHaveBeenCalledWith(row.walletId, row.id, {
          inlineErrorStatuses: 'any',
        })
        for (const other of kindCases.filter((kindCase) => kindCase.row.kind !== row.kind)) {
          expect(other.getHolding).not.toHaveBeenCalled()
        }
      },
    )

    it('shows the header but neither the stats, the movements nor the actions while the fetch is in flight', async () => {
      vi.mocked(holdingsApi.getStockHolding).mockReturnValue(new Promise(() => undefined))

      const wrapper = mountDrawer(stockRow)
      await flushPromises()

      expect(wrapper.get('h2[data-testid="drawer-title"]').text()).toBe('PETR4')
      expect(wrapper.find('[data-testid="drawer-stats"]').exists()).toBe(false)
      expect(wrapper.find('[data-testid="ledger-list"]').exists()).toBe(false)
      expect(wrapper.find('[data-testid="holding-actions"]').exists()).toBe(false)
    })

    it('renders the stats, the movements and the actions once the fetch resolves', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      expect(wrapper.find('[data-testid="drawer-stats"]').exists()).toBe(true)
      expect(wrapper.find('[data-testid="ledger-list"]').exists()).toBe(true)
      expect(wrapper.find('[data-testid="holding-actions"]').exists()).toBe(true)
    })

    it('keeps only the header when the fetch fails', async () => {
      vi.mocked(holdingsApi.getStockHolding).mockRejectedValue(new Error('500'))

      const wrapper = mountDrawer(stockRow)
      await flushPromises()

      expect(wrapper.get('h2[data-testid="drawer-title"]').text()).toBe('PETR4')
      expect(wrapper.find('[data-testid="ledger-list"]').exists()).toBe(false)
      expect(wrapper.find('[data-testid="holding-actions"]').exists()).toBe(false)
    })
  })

  describe('stats', () => {
    it('shows quantity, average price, invested amount and first purchase of a stock', async () => {
      const wrapper = await mountHistoryDrawer()

      expect(stat(wrapper, 'stat-quantity')).toBe('200')
      expect(stat(wrapper, 'stat-average-price')).toBe('R$ 28,26')
      expect(stat(wrapper, 'stat-invested')).toBe('R$ 5.652,00')
      expect(stat(wrapper, 'stat-first-movement')).toBe('12/01/2026')
    })

    it('shows the realised result of the detail', async () => {
      const wrapper = await mountHistoryDrawer()

      expect(stat(wrapper, 'stat-realized-result')).toBe('+R$ 646,00')
    })

    it('shows a realised result of zero rather than a dash', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, {
        ...stockDetailWithWithdrawals(),
        realizedProfit: 0,
      })

      expect(stat(wrapper, 'stat-realized-result')).not.toBe('—')
    })

    it('shows a dash as the realised result before any exit', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      expect(stat(wrapper, 'stat-realized-result')).toBe('—')
    })

    it('shows dashes for the quantity and the average price of a stock without a quantity', async () => {
      const wrapper = await mountLoadedDrawer(
        { ...stockRow, quantity: null },
        stockDetailWithoutWithdrawals(),
      )

      expect(stat(wrapper, 'stat-quantity')).toBe('—')
      expect(stat(wrapper, 'stat-average-price')).toBe('—')
    })

    it('shows a dash as the first purchase when there is none', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, {
        ...stockDetailWithoutWithdrawals(),
        firstPurchaseDate: null,
      })

      expect(stat(wrapper, 'stat-first-movement')).toBe('—')
    })

    it('shows the issuer, liquidity, coverage and value date of a fund', async () => {
      const wrapper = await mountLoadedDrawer(
        { ...fundRow, valueUpdatedOn: '2026-11-10', daysSinceValueUpdate: 45 },
        fundDetail({ issuer: 'Banco Aurora', liquidity: 'AT_MATURITY', fgcCoverage: 'COVERED' }),
      )

      expect(stat(wrapper, 'stat-liquidity')).toBe('No vencimento')
      expect(stat(wrapper, 'stat-issuer')).toBe('Banco Aurora')
      expect(stat(wrapper, 'stat-fgc-coverage')).toBe('Coberto')
      expect(wrapper.get('[data-testid="drawer-value-date"]').text()).toBe(
        'Valor atualizado em 10/11/2026 · há 45 dias',
      )
    })

    it('shows dashes for a fund without those attributes and no value date', async () => {
      const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

      expect(stat(wrapper, 'stat-liquidity')).toBe('—')
      expect(stat(wrapper, 'stat-issuer')).toBe('—')
      expect(stat(wrapper, 'stat-fgc-coverage')).toBe('—')
      expect(wrapper.find('[data-testid="drawer-value-date"]').exists()).toBe(false)
    })

    it('shows the invested amount, the first contribution and the fee rates of a fund', async () => {
      const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

      const stats = wrapper.get('[data-testid="drawer-stats"]').text()
      expect(stats).toContain('Investido')
      expect(stats).toContain('Primeiro aporte')
      expect(stats).toContain('Taxa de administração (% a.a.)')
      expect(stats).toContain('Taxa de performance (%)')
      expect(stats).not.toContain('Preço médio')
      expect(stat(wrapper, 'stat-invested')).toBe('R$ 3.000,00')
      expect(stat(wrapper, 'stat-first-movement')).toBe('10/01/2026')
    })

    it.each(kindCases)(
      'shows the fee rates only for a fund, not for a $label holding',
      async ({ row, detail }) => {
        const wrapper = await mountLoadedDrawer(row, detail())

        expect(wrapper.find('[data-testid="administration-fee-rate"]').exists()).toBe(
          row.kind === 'FUNDS',
        )
      },
    )

    it('shows an em dash for each rate that is null', async () => {
      const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

      expect(stat(wrapper, 'administration-fee-rate')).toBe('—')
      expect(stat(wrapper, 'performance-fee-rate')).toBe('—')
    })

    it('shows both rates as percentages', async () => {
      const wrapper = await mountLoadedDrawer(
        fundRow,
        fundDetail({ administrationFeeRate: 1.5, performanceFeeRate: 20 }),
      )

      expect(stat(wrapper, 'administration-fee-rate')).toBe('1,50%')
      expect(stat(wrapper, 'performance-fee-rate')).toBe('20,00%')
    })

    it('shows a rate of zero as 0,00% rather than a dash', async () => {
      const wrapper = await mountLoadedDrawer(
        fundRow,
        fundDetail({ administrationFeeRate: 0, performanceFeeRate: null }),
      )

      expect(stat(wrapper, 'administration-fee-rate')).toBe('0,00%')
      expect(stat(wrapper, 'performance-fee-rate')).toBe('—')
    })
  })

  describe('movements', () => {
    it('lists a holding with no withdrawals', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      expect(ledgerItems(wrapper)).toHaveLength(1)
      expect(onlyLedgerItem(wrapper).text()).toContain('Compra')
      expect(onlyLedgerItem(wrapper).text()).toContain('+300')
      expect(wrapper.text()).not.toContain('Venda')
    })

    it('counts the movements in the header', async () => {
      const wrapper = await mountHistoryDrawer()

      expect(wrapper.find('[data-testid="ledger-title"]').text()).toBe('Movimentações')
      expect(wrapper.find('[data-testid="ledger-count"]').text()).toBe('4')
    })

    it('keeps the order of the server, newest first, with signed quantities', async () => {
      const wrapper = await mountHistoryDrawer()

      const items = ledgerItems(wrapper)
      expect(items).toHaveLength(4)
      expect(items[3].text()).toContain('Compra')
      expect(items[3].text()).toContain('+300')
      expect(items[1].text()).toContain('Venda')
      expect(items[1].text()).toContain('−150')
      expect(deleteButton(items[3]).exists()).toBe(true)
      expect(deleteButton(items[1]).exists()).toBe(true)
    })

    it('shows the unit price and the amount of a purchase, with no result', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      const item = onlyLedgerItem(wrapper)
      expect(item.get('[data-testid="ledger-detail"]').text()).toBe('+300 × R$ 25,10')
      expect(item.get('[data-testid="ledger-amount"]').text()).toBe('R$ 7.530,00')
      expect(item.find('[data-testid="ledger-result"]').exists()).toBe(false)
    })

    it('shows the costs, the net amount and the signed profit of a withdrawal', async () => {
      const wrapper = await mountHistoryDrawer()

      const item = ledgerItemWith(wrapper, '10/05/2026')
      expect(item.get('[data-testid="ledger-detail"]').text()).toBe('−150 × R$ 30,50')
      expect(item.get('[data-testid="ledger-costs"]').text()).toBe('taxas + impostos R$ 130,00')
      expect(item.get('[data-testid="ledger-amount"]').text()).toBe('R$ 4.445,00')
      expect(item.get('[data-testid="ledger-result"]').text()).toBe('+R$ 206,00')
    })

    it('lists a crypto holding like a stock', async () => {
      const wrapper = await mountLoadedDrawer(cryptoRow, cryptoDetail())

      const item = onlyLedgerItem(wrapper)
      expect(item.text()).toContain('Compra')
      expect(item.get('[data-testid="ledger-detail"]').text()).toBe('+0,5 × R$ 200.000,00')
    })

    it('words a fund movement as Aporte and Resgate and describes it by its amount', async () => {
      const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

      const items = ledgerItems(wrapper)
      expect(items.map((item) => item.get('[data-testid="ledger-tag"]').text())).toEqual([
        'Resgate',
        'Aporte',
      ])
      const contribution = ledgerItemWith(wrapper, '10/01/2026')
      expect(contribution.get('[data-testid="ledger-detail"]').text()).toBe('Valor aportado')
      expect(contribution.get('[data-testid="ledger-amount"]').text()).toBe('R$ 4.000,00')
      expect(
        ledgerItemWith(wrapper, '10/05/2026').get('[data-testid="ledger-result"]').text(),
      ).toBe('−R$ 15,00')
    })

    it('shows a loss as a negative result', async () => {
      const wrapper = await mountHistoryDrawer({ entries: stockHistory({}, { profit: -80 }) })

      expect(
        ledgerItemWith(wrapper, '10/05/2026').get('[data-testid="ledger-result"]').text(),
      ).toBe('−R$ 80,00')
    })

    it('tags a reinvestment as Reinvestimento and offers no undo for it', async () => {
      const wrapper = await mountHistoryDrawer({
        entries: stockHistory({ type: 'REINVESTMENT' }),
      })

      const reinvestmentItem = ledgerItemWith(wrapper, '18/06/2026')
      expect(reinvestmentItem.text()).toContain('Reinvestimento')
      expect(deleteButton(reinvestmentItem).exists()).toBe(false)
      expect(deleteButton(ledgerItemWith(wrapper, '10/05/2026')).exists()).toBe(true)
    })

    it('describes a withdrawal without a quantity by its amount', async () => {
      const wrapper = await mountHistoryDrawer({
        entries: stockHistory({}, { quantity: null, unitPrice: null }),
      })

      expect(
        ledgerItemWith(wrapper, '10/05/2026').get('[data-testid="ledger-detail"]').text(),
      ).toBe('Valor resgatado')
    })

    it('shows the amounts in the display currency', async () => {
      vi.mocked(holdingsApi.getStockHolding).mockResolvedValue(stockDetailWithoutWithdrawals())
      const wrapper = mountDrawer({ ...stockRow, walletCurrency: 'USD' }, { conversionRate: 5 })
      await flushPromises()

      expect(useCurrencyStore().convert).toHaveBeenCalledWith(25.1, 'USD')
      expect(onlyLedgerItem(wrapper).get('[data-testid="ledger-detail"]').text()).toBe(
        '+300 × R$ 125,50',
      )
    })

    it('offers no delete buttons to a non-admin', async () => {
      const wrapper = await mountHistoryDrawer({ isAdmin: false })

      expect(wrapper.findAll('[data-testid="ledger-delete"]')).toHaveLength(0)
    })
  })

  describe('editing the details', () => {
    function pencil(wrapper: VueWrapper) {
      return wrapper.get('[data-testid="drawer-edit"]')
    }

    it.each(kindCases)(
      'opens the edit dialog from the pencil of a $label holding',
      async ({ row, detail }) => {
        const wrapper = await mountLoadedDrawer(row, detail())
        expect(pencil(wrapper).attributes('aria-label')).toBe('Editar investimento')

        await pencil(wrapper).trigger('click')

        expect(wrapper.find('[data-testid="modal-title"]').text()).toBe('Editar investimento')
      },
    )

    it('keeps the pencil disabled until the detail arrives', () => {
      vi.mocked(holdingsApi.getStockHolding).mockReturnValue(new Promise(() => {}))
      const wrapper = mountDrawer(stockRow)

      expect(pencil(wrapper).attributes('disabled')).toBeDefined()
    })

    it('saves the details, reloads the detail and reports the change', async () => {
      vi.mocked(holdingsApi.updateHoldingDetails).mockResolvedValue(fundDetail())
      const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

      await pencil(wrapper).trigger('click')
      await control(wrapper, 'edit-holding-name').setValue('Novo nome')
      await modalButton(wrapper, 'Salvar').trigger('click')
      await flushPromises()

      expect(holdingsApi.updateHoldingDetails).toHaveBeenCalledWith(
        'FUNDS',
        fundRow.walletId,
        fundRow.id,
        expect.objectContaining({ name: 'Novo nome' }),
      )
      expect(holdingsApi.getFundHolding).toHaveBeenCalledTimes(2)
      expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
      expect(wrapper.find('[data-testid="modal-card"]').exists()).toBe(false)
    })
  })

  describe('freezing', () => {
    function frozenOf(row: HoldingRow): HoldingRow {
      return { ...row, frozen: true }
    }

    it.each(kindCases)(
      'shows no snowflake and offers Congelar on an open $label holding',
      async ({ row, detail }) => {
        const wrapper = await mountLoadedDrawer(row, detail())

        expect(wrapper.find('[data-testid="frozen-tag"]').exists()).toBe(false)
        expect(wrapper.find('[data-testid="frozen-note"]').exists()).toBe(false)
        expect(actionLabels()).toContain('Congelar')
        expect(actionLabels()).not.toContain('Descongelar')
      },
    )

    it.each(kindCases)(
      'swaps the badge for the snowflake, notes the freeze and offers Descongelar on a frozen $label holding',
      async ({ row, detail }) => {
        const wrapper = await mountLoadedDrawer(frozenOf(row), detail())

        const badge = wrapper.get('[data-testid="frozen-tag"]')
        expect(badge.attributes('aria-label')).toBe('Congelado')
        expect(badge.find('.mdi-snowflake').exists()).toBe(true)
        expect(wrapper.get('[data-testid="frozen-note"]').text()).toBe(
          'Posição congelada: novas compras ficam bloqueadas.',
        )
        expect(actionLabels()).toContain('Descongelar')
        expect(actionLabels()).not.toContain('Congelar')
      },
    )

    it.each(kindCases)(
      'keeps the buy button enabled on an open $label holding',
      async ({ row, detail }) => {
        const wrapper = await mountLoadedDrawer(row, detail())

        const buyButton = wrapper.get('[data-testid="holding-add-position"]')
        expect(buyButton.text()).toBe(row.kind === 'FUNDS' ? 'Novo aporte' : 'Nova compra')
        expect(buyButton.attributes('disabled')).toBeUndefined()
      },
    )

    it.each(kindCases)(
      'disables the buy button and opens no modal on a frozen $label holding',
      async ({ row, detail }) => {
        const wrapper = await mountLoadedDrawer(frozenOf(row), detail())

        const buyButton = wrapper.get('[data-testid="holding-add-position"]')
        expect(buyButton.attributes('disabled')).toBeDefined()
        await clickBuy(wrapper)

        expect(document.body.querySelector('[data-testid="modal-card"]')).toBeNull()
      },
    )

    it.each(kindCases)(
      'freezes an open $label holding, reloads its detail and reports the change',
      async ({ row, detail, updateHolding, getHolding }) => {
        updateHolding.mockResolvedValue(detail())
        await mountLoadedDrawer(row, detail())

        await chooseAction('Congelar')

        expect(updateHolding).toHaveBeenCalledWith(row.walletId, row.id, { frozen: true })
        expect(getHolding).toHaveBeenCalledTimes(2)
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
      },
    )

    it.each(kindCases)(
      'unfreezes a frozen $label holding',
      async ({ row, detail, updateHolding, getHolding }) => {
        updateHolding.mockResolvedValue(detail())
        await mountLoadedDrawer(frozenOf(row), detail())

        await chooseAction('Descongelar')

        expect(updateHolding).toHaveBeenCalledWith(row.walletId, row.id, { frozen: false })
        expect(getHolding).toHaveBeenCalledTimes(2)
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
      },
    )

    it('lets a non-admin freeze a holding', async () => {
      vi.mocked(holdingsApi.updateStockHolding).mockResolvedValue(stockDetailWithoutWithdrawals())
      await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals(), { isAdmin: false })

      await chooseAction('Congelar')

      expect(holdingsApi.updateStockHolding).toHaveBeenCalledWith('wallet-1', 'holding-1', {
        frozen: true,
      })
    })

    it('reports nothing and keeps the drawer as it was when the toggle is rejected', async () => {
      vi.mocked(holdingsApi.updateStockHolding).mockRejectedValue(new Error('500'))
      await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      await chooseAction('Congelar')

      expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(1)
      expect(useOverviewStore().invalidate).not.toHaveBeenCalled()
    })

    it('reports a freeze that is saved after the drawer is gone', async () => {
      let saved = () => {}
      vi.mocked(holdingsApi.updateStockHolding).mockReturnValue(
        new Promise((resolve) => (saved = () => resolve(stockDetailWithoutWithdrawals()))),
      )
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())
      await chooseAction('Congelar')
      const { invalidate } = useOverviewStore()

      wrapper.unmount()
      saved()
      await flushPromises()

      expect(invalidate).toHaveBeenCalledOnce()
    })

    it('keeps every other action available on a frozen holding', async () => {
      const wrapper = await mountLoadedDrawer(frozenOf(stockRow), stockDetailWithoutWithdrawals())

      expect(actionLabels()).toEqual([
        'Registrar provento',
        'Vender / resgatar',
        'Reinvestir',
        'Mover para outra carteira',
        'Descongelar',
        'Remover investimento',
      ])
      await wrapper.get('[data-testid="drawer-update-price"]').trigger('click')
      expect(wrapper.find('[data-testid="modal-title"]').exists()).toBe(true)
    })
  })

  describe('purchase removal', () => {
    it.each(kindCases)(
      'removes a $label entry on confirm, reloads the detail and reports the change',
      async ({ row, detail, getHolding, deleteEntry, entryId }) => {
        deleteEntry.mockResolvedValue(undefined)
        const wrapper = await mountLoadedDrawer(row, detail())

        await deleteButton(purchaseItem(wrapper)).trigger('click')
        await confirmDialog('Remover')

        expect(deleteEntry).toHaveBeenCalledWith(row.walletId, row.id, entryId)
        expect(getHolding).toHaveBeenCalledTimes(2)
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
        expect(wrapper.emitted('close')).toBeUndefined()
      },
    )

    it('words the stock dialog and toast as a purchase', async () => {
      vi.mocked(holdingsApi.deleteStockLot).mockResolvedValue(undefined)
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      await deleteButton(onlyLedgerItem(wrapper)).trigger('click')
      await flushPromises()
      expect(document.body.textContent).toContain('Remover compra')
      await confirmDialog('Remover')

      expect(document.body.textContent).toContain('Compra removida.')
    })

    it('words the fund dialog and toast as a contribution', async () => {
      vi.mocked(holdingsApi.deleteFundContribution).mockResolvedValue(undefined)
      const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

      await deleteButton(purchaseItem(wrapper)).trigger('click')
      await flushPromises()
      expect(document.body.textContent).toContain('Remover aporte')
      await confirmDialog('Remover')

      expect(document.body.textContent).toContain('Aporte removido.')
    })

    it('keeps everything as it was when the dialog is cancelled', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      await deleteButton(onlyLedgerItem(wrapper)).trigger('click')
      await confirmDialog('Cancelar')

      expect(holdingsApi.deleteStockLot).not.toHaveBeenCalled()
      expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(1)
      expect(useOverviewStore().invalidate).not.toHaveBeenCalled()
    })
  })

  describe('withdrawal undo', () => {
    it('undoes the most recent withdrawal on confirm', async () => {
      vi.mocked(resultsApi.deleteStockWithdrawal).mockResolvedValue(undefined)
      const wrapper = await mountHistoryDrawer()

      await deleteButton(ledgerItemWith(wrapper, '18/06/2026')).trigger('click')
      await confirmDialog('Desfazer')

      expect(resultsApi.deleteStockWithdrawal).toHaveBeenCalledWith('wallet-1', 'holding-1', 'w-2')
      expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(2)
      expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
    })

    it('words the stock dialog and toast as a sale', async () => {
      vi.mocked(resultsApi.deleteStockWithdrawal).mockResolvedValue(undefined)
      const wrapper = await mountHistoryDrawer()

      await deleteButton(ledgerItemWith(wrapper, '18/06/2026')).trigger('click')
      await flushPromises()
      expect(document.body.textContent).toContain('Desfazer venda')
      await confirmDialog('Desfazer')

      expect(document.body.textContent).toContain('Venda desfeita.')
    })

    it('undoes a crypto sale through the crypto endpoint', async () => {
      vi.mocked(resultsApi.deleteCryptoWithdrawal).mockResolvedValue(undefined)
      const wrapper = await mountLoadedDrawer(cryptoRow, cryptoDetail(), {
        entries: [withdrawalOf({ id: 'cw-1', date: '2026-04-01', quantity: 0.1 }), cryptoPurchase],
      })

      await deleteButton(ledgerItemWith(wrapper, '01/04/2026')).trigger('click')
      await confirmDialog('Desfazer')

      expect(resultsApi.deleteCryptoWithdrawal).toHaveBeenCalledWith(
        'wallet-3',
        'holding-3',
        'cw-1',
      )
      expect(holdingsApi.getCryptoHolding).toHaveBeenCalledTimes(2)
    })

    it('words a fund withdrawal as a redemption and undoes it through the fund endpoint', async () => {
      vi.mocked(resultsApi.deleteFundWithdrawal).mockResolvedValue(undefined)
      const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

      await deleteButton(ledgerItemWith(wrapper, '10/05/2026')).trigger('click')
      await flushPromises()
      expect(document.body.textContent).toContain('Desfazer resgate')
      await confirmDialog('Desfazer')

      expect(resultsApi.deleteFundWithdrawal).toHaveBeenCalledWith('wallet-2', 'holding-2', 'fw-1')
      expect(document.body.textContent).toContain('Resgate desfeito.')
    })

    it('lets the server reject undoing a withdrawal that is not the most recent, without reloading', async () => {
      vi.mocked(resultsApi.deleteStockWithdrawal).mockRejectedValue(new Error('409 Conflict'))
      const wrapper = await mountHistoryDrawer()

      await deleteButton(ledgerItemWith(wrapper, '10/05/2026')).trigger('click')
      await confirmDialog('Desfazer')

      expect(resultsApi.deleteStockWithdrawal).toHaveBeenCalledWith('wallet-1', 'holding-1', 'w-1')
      expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(1)
      expect(useOverviewStore().invalidate).not.toHaveBeenCalled()
    })
  })

  describe('editing a purchase or contribution', () => {
    function rejectionOf(detail: string) {
      return Object.assign(new Error('400'), {
        isAxiosError: true,
        response: { status: 400, data: { detail } },
      })
    }

    async function openEdit(wrapper: VueWrapper) {
      await purchaseItem(wrapper).get('[data-testid="ledger-edit"]').trigger('click')
      await flushPromises()
    }

    it('shows dates as plain text and no inline date editor', async () => {
      const wrapper = await mountHistoryDrawer()

      const purchase = ledgerItemWith(wrapper, '+300')
      const sale = ledgerItemWith(wrapper, '4.445,00')
      expect(purchase.get('[data-testid="ledger-date"]').text()).toBe('12/01/2026')
      expect(sale.get('[data-testid="ledger-date"]').text()).toBe('10/05/2026')
      expect(wrapper.find('[data-testid="ledger-date"] button').exists()).toBe(false)
      expect(sale.find('[data-testid="ledger-edit"]').exists()).toBe(false)
    })

    it.each(kindCases)(
      'opens the add dialog prefilled for a $label entry and saves the correction',
      async ({ row, detail, getHolding, updateEntry, entryId, dateField, purchase }) => {
        updateEntry.mockResolvedValue(undefined)
        const wrapper = await mountLoadedDrawer(row, detail())

        await openEdit(wrapper)

        const isFund = row.kind === 'FUNDS'
        expect(wrapper.find('[data-testid="modal-title"]').text()).toBe(
          isFund ? 'Editar aporte' : 'Editar compra',
        )
        expect(wrapper.find('[data-testid="modal-body"]').text()).toContain(
          `${row.ticker ?? row.name} · ${row.walletName} · registrada em`,
        )
        const changedField = modalField(wrapper, isFund ? 'Valor aportado' : 'Quantidade')
        const save = modalButton(wrapper, 'Salvar alterações')
        expect(save.attributes('disabled')).toBeDefined()

        await changedField.setValue(isFund ? '4500,00' : '3')
        await flushPromises()
        expect(wrapper.find('[data-testid="position-impact"]').text()).toContain('Antes:')
        await save.trigger('click')
        await flushPromises()

        expect(updateEntry).toHaveBeenCalledWith(
          row.walletId,
          row.id,
          entryId,
          isFund
            ? { [dateField]: '2026-01-10', amount: 4500 }
            : { [dateField]: purchase.date, quantity: 3, price: purchase.unitPrice },
        )
        expect(getHolding).toHaveBeenCalledTimes(2)
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
        expect(wrapper.find('[data-testid="modal-card"]').exists()).toBe(false)
        expect(document.body.textContent).toContain(
          isFund ? 'Aporte atualizado!' : 'Compra atualizada!',
        )
      },
    )

    it('keeps the dialog open with the server message when the correction is rejected', async () => {
      vi.mocked(holdingsApi.updateStockLot).mockRejectedValue(
        rejectionOf('A quantidade das compras não pode ficar abaixo da quantidade já vendida'),
      )
      const wrapper = await mountHistoryDrawer()

      await openEdit(wrapper)
      await modalField(wrapper, 'Quantidade').setValue('10')
      await modalButton(wrapper, 'Salvar alterações').trigger('click')
      await flushPromises()

      expect(wrapper.find('[data-testid="position-error"]').text()).toContain(
        'não pode ficar abaixo da quantidade já vendida',
      )
      expect(wrapper.find('[data-testid="modal-card"]').exists()).toBe(true)
      expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(1)
      expect(useOverviewStore().invalidate).not.toHaveBeenCalled()
    })

    it('discards the changes when the dialog is cancelled', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      await openEdit(wrapper)
      await modalField(wrapper, 'Quantidade').setValue('10')
      await modalButton(wrapper, 'Cancelar').trigger('click')
      await flushPromises()

      expect(wrapper.find('[data-testid="modal-card"]').exists()).toBe(false)
      expect(holdingsApi.updateStockLot).not.toHaveBeenCalled()
      expect(wrapper.emitted('close')).toBeUndefined()
    })

    it('lets a non-admin edit a purchase', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals(), {
        isAdmin: false,
      })

      await openEdit(wrapper)

      expect(wrapper.find('[data-testid="modal-title"]').text()).toBe('Editar compra')
    })

    it('lets a purchase of a frozen holding be corrected', async () => {
      const wrapper = await mountLoadedDrawer(
        { ...stockRow, frozen: true },
        stockDetailWithoutWithdrawals(),
      )

      await openEdit(wrapper)

      expect(wrapper.find('[data-testid="modal-title"]').text()).toBe('Editar compra')
    })

    it('opens the add dialog empty again after an edit was closed', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

      await openEdit(wrapper)
      await modalButton(wrapper, 'Cancelar').trigger('click')
      await flushPromises()
      await clickBuy(wrapper)

      expect(wrapper.find('[data-testid="modal-title"]').text()).toBe('Registrar compra')
      expect(modalField(wrapper, 'Quantidade').element.value).toBe('')
    })
  })

  describe('actions', () => {
    it('shows the buy action as its own button and every other action behind Mais ações', async () => {
      const wrapper = await mountHistoryDrawer()

      expect(wrapper.get('[data-testid="holding-add-position"]').text()).toBe('Nova compra')
      expect(wrapper.find('[data-testid="holding-actions"] button').text()).toBe('Mais ações')
      expect(actionLabels()).toEqual([
        'Registrar provento',
        'Vender / resgatar',
        'Reinvestir',
        'Mover para outra carteira',
        'Congelar',
        'Remover investimento',
      ])
    })

    it('words the crypto actions as purchases and prices', async () => {
      const wrapper = await mountLoadedDrawer(cryptoRow, cryptoDetail())

      expect(wrapper.get('[data-testid="holding-add-position"]').text()).toBe('Nova compra')
      expect(wrapper.get('[data-testid="drawer-update-price"]').attributes('aria-label')).toBe(
        'Atualizar preço',
      )
      expect(actionLabels()).toContain('Vender / resgatar')
    })

    it('uses the fund wording and hides Remover from a non-admin', async () => {
      const wrapper = await mountLoadedDrawer(fundRow, fundDetail(), { isAdmin: false })

      expect(wrapper.get('[data-testid="holding-add-position"]').text()).toBe('Novo aporte')
      expect(actionLabels()).toEqual([
        'Resgatar',
        'Reinvestir',
        'Mover para outra carteira',
        'Congelar',
      ])
    })

    describe('fund maturity', () => {
      const maturingFund = { ...fundRow, maturityDate: '2027-01-15', daysToMaturity: 25 }

      it('shows the maturity under the title and in its own tile', async () => {
        const wrapper = await mountLoadedDrawer(maturingFund, fundDetail())

        const subtitle = wrapper.get('[data-testid="holding-subtitle"]')
        expect(subtitle.text()).toBe('Vence em 15/01/2027 · 25 dias')
        expect(subtitle.classes()).toContain('has-text-warning-on-scheme')
        expect(stat(wrapper, 'stat-maturity')).toBe('15/01/2027')
      })

      it('shows a dash for a fund without a date', async () => {
        const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

        expect(wrapper.get('[data-testid="holding-subtitle"]').text()).toBe('Fundo de investimento')
        expect(stat(wrapper, 'stat-maturity')).toBe('—')
      })
    })

    describe('register purchase', () => {
      it('records a stock purchase, reloads the detail and reports the change', async () => {
        vi.mocked(holdingsApi.addStockLot).mockResolvedValue(newLot)
        const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

        await clickBuy(wrapper)
        expect(wrapper.find('[data-testid="modal-title"]').text()).toBe('Registrar compra')
        const quantityInput = modalField(wrapper, 'Quantidade')
        const priceInput = modalField(wrapper, 'Preço')
        await quantityInput.setValue('10')
        await priceInput.setValue('30,00')
        await modalButton(wrapper, 'Registrar compra').trigger('click')
        await flushPromises()

        expect(holdingsApi.addStockLot).toHaveBeenCalledWith(
          'wallet-1',
          'holding-1',
          expect.objectContaining({ quantity: 10, price: 30 }),
        )
        expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(2)
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
        expect(wrapper.find('[data-testid="modal-card"]').exists()).toBe(false)
      })

      it('records a crypto purchase through the crypto endpoint', async () => {
        vi.mocked(holdingsApi.addCryptoLot).mockResolvedValue(newLot)
        const wrapper = await mountLoadedDrawer(cryptoRow, cryptoDetail())

        await clickBuy(wrapper)
        const quantityInput = modalField(wrapper, 'Quantidade')
        const priceInput = modalField(wrapper, 'Preço')
        await quantityInput.setValue('0,1')
        await priceInput.setValue('190000,00')
        await modalButton(wrapper, 'Registrar compra').trigger('click')
        await flushPromises()

        expect(holdingsApi.addCryptoLot).toHaveBeenCalledWith(
          'wallet-3',
          'holding-3',
          expect.objectContaining({ quantity: 0.1, price: 190000 }),
        )
        expect(holdingsApi.getCryptoHolding).toHaveBeenCalledTimes(2)
      })

      it('records a fund contribution', async () => {
        vi.mocked(holdingsApi.addContribution).mockResolvedValue(newContribution)
        const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

        await clickBuy(wrapper)
        expect(wrapper.find('[data-testid="modal-title"]').text()).toBe('Registrar aporte')
        await modalField(wrapper, 'Valor aportado').setValue('500,00')
        await modalButton(wrapper, 'Registrar aporte').trigger('click')
        await flushPromises()

        expect(holdingsApi.addContribution).toHaveBeenCalledWith(
          'wallet-2',
          'holding-2',
          expect.objectContaining({ amount: 500 }),
        )
        expect(holdingsApi.getFundHolding).toHaveBeenCalledTimes(2)
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
      })

      it('closes the modal without recording anything when cancelled', async () => {
        const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

        await clickBuy(wrapper)
        await modalButton(wrapper, 'Cancelar').trigger('click')
        await flushPromises()

        expect(wrapper.find('[data-testid="modal-card"]').exists()).toBe(false)
        expect(holdingsApi.addStockLot).not.toHaveBeenCalled()
        expect(useOverviewStore().invalidate).not.toHaveBeenCalled()
        expect(wrapper.emitted('close')).toBeUndefined()
      })
    })

    describe('update price', () => {
      it('pre-fills the current price of a stock and saves the new one', async () => {
        vi.mocked(holdingsApi.updateStockHolding).mockResolvedValue(stockDetailWithoutWithdrawals())
        const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

        await wrapper.get('[data-testid="drawer-update-price"]').trigger('click')
        const priceInput = modalNumberInput(wrapper)
        expect(priceInput.element.value).toBe('34,80')
        await priceInput.setValue('40,00')
        await modalButton(wrapper, 'Salvar').trigger('click')
        await flushPromises()

        expect(holdingsApi.updateStockHolding).toHaveBeenCalledWith('wallet-1', 'holding-1', {
          currentPrice: 40,
        })
        expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(2)
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
      })

      it('pre-fills the current price of a crypto and saves the new one', async () => {
        vi.mocked(holdingsApi.updateCryptoHolding).mockResolvedValue(cryptoDetail())
        const wrapper = await mountLoadedDrawer(cryptoRow, cryptoDetail())

        await wrapper.get('[data-testid="drawer-update-price"]').trigger('click')
        const priceInput = modalNumberInput(wrapper)
        expect(priceInput.element.value).toBe('180.000')
        await priceInput.setValue('185000,00')
        await modalButton(wrapper, 'Salvar').trigger('click')
        await flushPromises()

        expect(holdingsApi.updateCryptoHolding).toHaveBeenCalledWith('wallet-3', 'holding-3', {
          currentPrice: 185000,
        })
      })

      it('pre-fills the current value of a fund and saves the new one', async () => {
        vi.mocked(holdingsApi.updateFundHolding).mockResolvedValue(fundDetail())
        const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

        await wrapper.get('[data-testid="drawer-update-price"]').trigger('click')
        const valueInput = modalNumberInput(wrapper)
        expect(valueInput.element.value).toBe('3.000,00')
        await valueInput.setValue('3300,00')
        await modalButton(wrapper, 'Salvar').trigger('click')
        await flushPromises()

        expect(holdingsApi.updateFundHolding).toHaveBeenCalledWith('wallet-2', 'holding-2', {
          currentValue: 3300,
        })
        expect(holdingsApi.getFundHolding).toHaveBeenCalledTimes(2)
      })

      it('offers a single field in the update modal of a fund', async () => {
        const wrapper = await mountLoadedDrawer(
          fundRow,
          fundDetail({ administrationFeeRate: 1.5, performanceFeeRate: 20 }),
        )

        await wrapper.get('[data-testid="drawer-update-price"]').trigger('click')

        expect(modalNumberInputs(wrapper)).toHaveLength(1)
        expect(document.querySelector('[data-testid="modal-card"]')?.textContent).not.toContain(
          'Taxa de administração',
        )
      })
    })

    describe('withdraw', () => {
      it('records a partial withdrawal, reloads the detail and keeps the drawer', async () => {
        vi.mocked(resultsApi.withdrawFromStockHolding).mockResolvedValue(undefined)
        const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

        await chooseAction(withdrawLabel(stockRow))
        expect(wrapper.find('[data-testid="modal-title"]').text()).toBe('Vender / resgatar')
        const quantityInput = modalField(wrapper, 'Quantidade')
        const priceInput = modalField(wrapper, 'Preço unitário')
        await quantityInput.setValue('50')
        await priceInput.setValue('40,00')
        await modalButton(wrapper, 'Resgatar').trigger('click')
        await flushPromises()

        expect(resultsApi.withdrawFromStockHolding).toHaveBeenCalledWith(
          'wallet-1',
          'holding-1',
          expect.objectContaining({ quantity: 50, unitPrice: 40 }),
        )
        expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(2)
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
        expect(wrapper.emitted('deleted')).toBeUndefined()
      })

      it('closes through the deleted event, without reloading, when the whole position is withdrawn', async () => {
        vi.mocked(resultsApi.withdrawFromStockHolding).mockResolvedValue(undefined)
        const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

        await chooseAction(withdrawLabel(stockRow))
        const quantityInput = modalField(wrapper, 'Quantidade')
        const priceInput = modalField(wrapper, 'Preço unitário')
        await quantityInput.setValue('200')
        await priceInput.setValue('40,00')
        await modalButton(wrapper, 'Resgatar').trigger('click')
        await flushPromises()

        expect(wrapper.emitted('deleted')).toHaveLength(1)
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
        expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(1)
      })

      it('treats a fund withdrawal of the whole current value as a full exit', async () => {
        vi.mocked(resultsApi.withdrawFromFundHolding).mockResolvedValue(undefined)
        const wrapper = await mountLoadedDrawer(fundRow, fundDetail())

        await chooseAction(withdrawLabel(fundRow))
        await modalField(wrapper, 'Valor resgatado').setValue('3000,00')
        await modalButton(wrapper, 'Resgatar').trigger('click')
        await flushPromises()

        expect(resultsApi.withdrawFromFundHolding).toHaveBeenCalledWith(
          'wallet-2',
          'holding-2',
          expect.objectContaining({ amount: 3000 }),
        )
        expect(wrapper.emitted('deleted')).toHaveLength(1)
      })

      it('withdraws from a crypto holding through the crypto endpoint', async () => {
        vi.mocked(resultsApi.withdrawFromCryptoHolding).mockResolvedValue(undefined)
        const wrapper = await mountLoadedDrawer(cryptoRow, cryptoDetail())

        await chooseAction(withdrawLabel(cryptoRow))
        const quantityInput = modalField(wrapper, 'Quantidade')
        const priceInput = modalField(wrapper, 'Preço unitário')
        await quantityInput.setValue('0,1')
        await priceInput.setValue('190000,00')
        await modalButton(wrapper, 'Resgatar').trigger('click')
        await flushPromises()

        expect(resultsApi.withdrawFromCryptoHolding).toHaveBeenCalledWith(
          'wallet-3',
          'holding-3',
          expect.objectContaining({ quantity: 0.1, unitPrice: 190000 }),
        )
        expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
      })
    })

    describe('reinvest and move', () => {
      it('opens Reinvestir with this holding as the source and reports the relocation', async () => {
        const wrapper = await mountHistoryDrawer()
        const reinvestmentsStore = useReinvestmentsStore()
        vi.mocked(reinvestmentsStore.reinvest).mockResolvedValue(undefined)
        vi.mocked(holdingsApi.findAll).mockResolvedValue(
          pagedResponse([stockRow, { ...stockRow, id: 'holding-9', ticker: 'VALE3' }], {
            size: 500,
          }),
        )

        await chooseAction('Reinvestir')

        expect((control(wrapper, 'reinvest-source').element as HTMLSelectElement).value).toBe(
          'holding-1',
        )

        await control(wrapper, 'reinvest-destination').setValue('holding-9')
        await control(wrapper, 'reinvest-quantity').setValue('10')
        await wrapper.find('[data-testid="reinvest-submit"]').trigger('click')
        await flushPromises()

        expect(reinvestmentsStore.reinvest).toHaveBeenCalledTimes(1)
        expect(wrapper.emitted('relocated')).toHaveLength(1)
      })

      it('opens Mover with this holding preselected in its own wallet', async () => {
        const wrapper = await mountHistoryDrawer()
        const wallet = walletResponse({
          name: 'Carteira B3',
          holdingCount: 1,
          totalInvested: 5652,
          currentValue: 6960,
          gain: 1308,
          gainPct: 23.1,
        })
        const walletsStore = useWalletsStore()
        walletsStore.wallets = [wallet, { ...wallet, id: 'wallet-2', name: 'Outra' }]
        walletsStore.walletById = (id: string) => (id === wallet.id ? wallet : undefined)

        await chooseAction('Mover para outra carteira')

        expect(wrapper.text()).toContain('Mover investimentos')
        expect(wrapper.find('[data-testid="move-origin"]').exists()).toBe(false)
        expect(holdingsApi.findAll).toHaveBeenCalledWith({ walletId: 'wallet-1', size: 500 })
        expect(wrapper.get('[data-testid="move-item"]').classes()).toContain('is-selected')
      })
    })

    describe('remove', () => {
      it.each(kindCases)(
        'removes the $label holding on confirm and reports it as deleted',
        async ({ row, detail, deleteHolding }) => {
          deleteHolding.mockResolvedValue(undefined)
          const wrapper = await mountLoadedDrawer(row, detail())

          await chooseAction('Remover investimento')
          await flushPromises()
          expect(document.body.textContent).toContain('Remover investimento')
          await confirmDialog('Remover')

          expect(deleteHolding).toHaveBeenCalledWith(row.walletId, row.id)
          expect(wrapper.emitted('deleted')).toHaveLength(1)
        },
      )

      it('removes nothing when the dialog is cancelled', async () => {
        const wrapper = await mountLoadedDrawer(stockRow, stockDetailWithoutWithdrawals())

        await chooseAction('Remover investimento')
        await confirmDialog('Cancelar')

        expect(holdingsApi.deleteStockHolding).not.toHaveBeenCalled()
        expect(wrapper.emitted('deleted')).toBeUndefined()
      })
    })
  })

  describe('loading overlay', () => {
    it('covers the drawer while the detail is being fetched and leaves once it arrives', async () => {
      const [{ row, detail, getHolding }] = kindCases
      let resolveDetail!: (loaded: HoldingDetail) => void
      getHolding.mockReturnValue(
        new Promise<HoldingDetail>((resolve) => {
          resolveDetail = resolve
        }),
      )

      const wrapper = mountDrawer(row)
      await flushPromises()
      expect(wrapper.findAll('.loading-overlay')).toHaveLength(1)

      resolveDetail(detail())
      await flushPromises()
      expect(wrapper.find('.loading-overlay').exists()).toBe(false)
    })

    it('leaves the overlay once a failed fetch settles', async () => {
      const [{ row, getHolding }] = kindCases
      getHolding.mockRejectedValue(new Error('boom'))

      const wrapper = mountDrawer(row)
      await flushPromises()

      expect(wrapper.find('.loading-overlay').exists()).toBe(false)
    })
  })

  describe('loading the history in pages', () => {
    let observer: ReturnType<typeof stubIntersectionObserver>

    beforeEach(() => {
      observer = stubIntersectionObserver()
    })

    afterEach(() => {
      vi.unstubAllGlobals()
    })

    function page(from: number, count: number) {
      return Array.from({ length: count }, (_, index) => purchaseOf({ id: `lot-${from + index}` }))
    }

    async function mountPagedDrawer(kindCase: KindCase) {
      kindCase.getLedger.mockResolvedValueOnce(sliceOf(page(1, 10), false))
      const wrapper = await mountLoadedDrawer(kindCase.row, {
        ...kindCase.detail(),
        movementCount: 23,
        firstPurchaseDate: '2024-03-09',
      })
      await flushPromises()
      return wrapper
    }

    async function scrollToEnd() {
      observer.scrollIntoView()
      await flushPromises()
    }

    it.each(kindCases)(
      'loads the next ten of a $label holding when the end comes into view',
      async (kindCase) => {
        const wrapper = await mountPagedDrawer(kindCase)

        expect(ledgerItems(wrapper)).toHaveLength(10)
        expect(wrapper.get('[data-testid="ledger-count"]').text()).toBe('23')
        expect(stat(wrapper, 'stat-first-movement')).toBe('09/03/2024')
        kindCase.getLedger.mockResolvedValueOnce({ ...sliceOf(page(11, 10), false), number: 1 })
        await scrollToEnd()

        expect(ledgerItems(wrapper)).toHaveLength(20)
        expect(kindCase.getLedger).toHaveBeenLastCalledWith(
          kindCase.row.walletId,
          kindCase.row.id,
          {
            page: 1,
            size: 10,
          },
          undefined,
        )
        expect(observer.active()).toHaveLength(1)
      },
    )

    it('does not retry a failed page on its own, only from Tentar de novo', async () => {
      const [stock] = kindCases
      const wrapper = await mountPagedDrawer(stock)
      stock.getLedger.mockRejectedValueOnce(new Error('500'))

      await scrollToEnd()
      await scrollToEnd()

      expect(stock.getLedger).toHaveBeenCalledTimes(2)
      stock.getLedger.mockResolvedValueOnce({ ...sliceOf(page(11, 2)), number: 1 })
      const retry = wrapper
        .findAll('[data-testid="ledger-more"] button')
        .find((button) => button.text() === 'Tentar de novo')!
      await retry.trigger('click')
      await flushPromises()

      expect(ledgerItems(wrapper)).toHaveLength(12)
      expect(wrapper.get('[data-testid="ledger-more"]').text()).toBe(
        'Todas as movimentações foram carregadas',
      )
    })

    it('keeps the loaded pages on screen after an entry is removed', async () => {
      const [stock] = kindCases
      vi.mocked(holdingsApi.deleteStockLot).mockResolvedValue(undefined)
      const wrapper = await mountPagedDrawer(stock)
      stock.getLedger.mockResolvedValueOnce({ ...sliceOf(page(11, 10), false), number: 1 })
      await scrollToEnd()
      stock.getLedger.mockResolvedValueOnce({ ...sliceOf(page(21, 10), false), number: 2 })
      await scrollToEnd()
      stock.getLedger.mockResolvedValueOnce(sliceOf(page(1, 30), false))

      await deleteButton(ledgerItems(wrapper)[25]).trigger('click')
      await confirmDialog('Remover')

      expect(stock.getLedger).toHaveBeenLastCalledWith(
        'wallet-1',
        'holding-1',
        {
          page: 0,
          size: 30,
        },
        undefined,
      )
      expect(ledgerItems(wrapper)).toHaveLength(30)
    })
  })

  describe('payments', () => {
    const paid = purchaseOf({
      id: 'income-1',
      type: 'INCOME',
      date: '2026-12-11',
      quantity: null,
      unitPrice: null,
      grossAmount: 312,
      taxes: 54.6,
      netAmount: 257.4,
      incomeType: 'INTEREST_ON_EQUITY',
    })

    function paidDetail(): StockHoldingDetail {
      return {
        ...stockDetailWithoutWithdrawals(),
        incomeTotal: 257.4,
        lastIncomeType: 'INTEREST_ON_EQUITY',
      }
    }

    function mountPaidDrawer(row: HoldingRow = stockRow) {
      return mountLoadedDrawer(row, paidDetail(), { entries: [paid] })
    }

    async function typeGross(wrapper: VueWrapper, value: string) {
      await modalField(wrapper, 'Valor bruto').setValue(value)
      await wrapper.get('[data-testid="income-submit"]').trigger('click')
      await flushPromises()
    }

    it('shows what a stock has received after its realized result', async () => {
      const wrapper = await mountPaidDrawer()

      const labels = wrapper.findAll('[data-testid="drawer-stat"] dt').map((label) => label.text())
      expect(labels.indexOf('Proventos recebidos')).toBe(labels.indexOf('Resultado realizado') + 1)
      expect(stat(wrapper, 'stat-income')).toBe('+R$ 257,40')
    })

    it('shows a dash for a stock with no payments', async () => {
      const wrapper = await mountLoadedDrawer(stockRow, {
        ...stockDetailWithoutWithdrawals(),
        incomeTotal: null,
      })

      expect(stat(wrapper, 'stat-income')).toBe('—')
    })

    it('has neither the tile nor the action on a crypto holding', async () => {
      const wrapper = await mountLoadedDrawer(cryptoRow, cryptoDetail())

      expect(wrapper.find('[data-testid="stat-income"]').exists()).toBe(false)
      expect(actionLabels()).not.toContain('Registrar provento')
    })

    it('records a payment on a frozen stock and reloads the history', async () => {
      vi.mocked(incomeApi.create).mockResolvedValue()
      const wrapper = await mountPaidDrawer({ ...stockRow, frozen: true })

      await chooseAction('Registrar provento')
      await typeGross(wrapper, '40,00')

      expect(incomeApi.create).toHaveBeenCalledWith(
        'wallet-1',
        'holding-1',
        expect.objectContaining({ type: 'INTEREST_ON_EQUITY', grossAmount: 40, tax: 0 }),
      )
      expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(2)
      expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
      expect(document.body.querySelector('[data-testid="modal-card"]')).toBeNull()
    })

    it('edits a payment from the history', async () => {
      vi.mocked(incomeApi.update).mockResolvedValue()
      const wrapper = await mountPaidDrawer()

      await wrapper.get('[data-testid="ledger-edit"]').trigger('click')
      await flushPromises()
      expect(document.body.textContent).toContain('registrado em 11/12/2026')
      await typeGross(wrapper, '320,00')

      expect(incomeApi.update).toHaveBeenCalledWith('wallet-1', 'holding-1', 'income-1', {
        incomeDate: '2026-12-11',
        type: 'INTEREST_ON_EQUITY',
        grossAmount: 320,
        tax: 54.6,
      })
      expect(holdingsApi.getStockHolding).toHaveBeenCalledTimes(2)
    })

    it('removes a payment from the history', async () => {
      vi.mocked(incomeApi.remove).mockResolvedValue()
      const wrapper = await mountPaidDrawer()

      await wrapper.get('[data-testid="ledger-delete"]').trigger('click')
      await confirmDialog('Remover')

      expect(incomeApi.remove).toHaveBeenCalledWith('wallet-1', 'holding-1', 'income-1')
      expect(useOverviewStore().invalidate).toHaveBeenCalledOnce()
    })
  })
})

describe('HoldingDrawer load failure', () => {
  it('shows the error with a retry that asks for the holding again', async () => {
    vi.mocked(holdingsApi.getStockHolding).mockReset()
    vi.mocked(holdingsApi.getStockHolding).mockRejectedValue(new Error('500'))
    mountDrawer(stockRow)
    await flushPromises()
    vi.mocked(holdingsApi.getStockHolding).mockClear()

    document.body.querySelector<HTMLButtonElement>('[data-testid="load-error"] button')!.click()
    await flushPromises()

    expect(holdingsApi.getStockHolding).toHaveBeenCalledOnce()
  })
})
