import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ref } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { useHoldingDetail } from './useHoldingDetail'
import { holdingsApi } from '@/api/holdings'
import { incomeApi } from '@/api/income'
import { resultsApi } from '@/api/results'
import type {
  CryptoHoldingDetail,
  FundHoldingDetail,
  HoldingDetail,
  HoldingLedgerEntry,
  HoldingRow,
  StockHoldingDetail,
} from '@/types'

const { dialogConfirm, toastOpen } = vi.hoisted(() => ({
  dialogConfirm: vi.fn(),
  toastOpen: vi.fn(),
}))

vi.mock('buefy', async (importOriginal) => ({
  ...(await importOriginal<typeof import('buefy')>()),
  useDialog: () => ({ confirm: dialogConfirm }),
  useToast: () => ({ open: toastOpen }),
}))

vi.mock('@/api/holdings', () => ({
  holdingsApi: {
    getStockHolding: vi.fn(),
    getCryptoHolding: vi.fn(),
    getFundHolding: vi.fn(),
    getStockLedger: vi.fn(),
    getCryptoLedger: vi.fn(),
    getFundLedger: vi.fn(),
    updateStockHolding: vi.fn(),
    updateCryptoHolding: vi.fn(),
    updateFundHolding: vi.fn(),
    deleteStockHolding: vi.fn(),
    deleteCryptoHolding: vi.fn(),
    deleteFundHolding: vi.fn(),
    deleteStockLot: vi.fn(),
    deleteCryptoLot: vi.fn(),
    deleteFundContribution: vi.fn(),
  },
}))

vi.mock('@/api/income', () => ({ incomeApi: { remove: vi.fn() } }))

vi.mock('@/api/results', () => ({
  resultsApi: {
    deleteStockWithdrawal: vi.fn(),
    deleteCryptoWithdrawal: vi.fn(),
    deleteFundWithdrawal: vi.fn(),
  },
}))

const stockRow: HoldingRow = {
  id: 'holding-1',
  maturityDate: null,
  daysToMaturity: null,
  kind: 'STOCKS',
  name: 'Petróleo Brasileiro',
  ticker: 'PETR4',
  typeLabel: 'Ação PN',
  segmentLabel: null,
  walletId: 'wallet-1',
  walletName: 'Carteira B3',
  walletCurrency: 'BRL',
  quantity: 300,
  costBasis: 7530,
  currentPrice: 34.8,
  currentValue: 10440,
  gain: 2910,
  gainPct: 38.6,
  frozen: false,
}

const cryptoRow: HoldingRow = {
  ...stockRow,
  id: 'holding-3',
  kind: 'CRYPTO',
  ticker: 'BTC',
  walletId: 'wallet-3',
}

const fundRow: HoldingRow = {
  ...stockRow,
  id: 'holding-2',
  kind: 'FUNDS',
  ticker: null,
  walletId: 'wallet-2',
  quantity: null,
  currentPrice: null,
}

const stockDetail: StockHoldingDetail = {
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

const cryptoDetail: CryptoHoldingDetail = {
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

const fundDetail: FundHoldingDetail = {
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
  movementCount: 1,
  firstPurchaseDate: '2026-01-10',
  realizedProfit: null,
}

function entryOf(id: string): HoldingLedgerEntry {
  return {
    id,
    type: 'PURCHASE',
    date: '2026-01-12',
    quantity: 1,
    unitPrice: 10,
    grossAmount: null,
    fees: null,
    taxes: null,
    netAmount: 10,
    profit: null,
    incomeType: null,
  }
}

function entries(from: number, count: number) {
  return Array.from({ length: count }, (_, index) => entryOf(`entry-${from + index}`))
}

function sliceOf(content: HoldingLedgerEntry[], last = true, number = 0) {
  return { content, number, last }
}

type ApiMock = ReturnType<typeof vi.fn>

interface KindCase {
  label: string
  row: HoldingRow
  detail: HoldingDetail
  ledgerEntryId: string
  fetch: ApiMock
  fetchLedger: ApiMock
  setFrozen: ApiMock
  removeHolding: ApiMock
  removeEntry: ApiMock
  removeWithdrawal: ApiMock
  removeEntryTitle: string
  entryRemoved: string
  removeWithdrawalTitle: string
  withdrawalRemoved: string
}

const kindCases: KindCase[] = [
  {
    label: 'stock',
    row: stockRow,
    detail: stockDetail,
    ledgerEntryId: 'lot-1',
    fetch: vi.mocked(holdingsApi.getStockHolding),
    fetchLedger: vi.mocked(holdingsApi.getStockLedger),
    setFrozen: vi.mocked(holdingsApi.updateStockHolding),
    removeHolding: vi.mocked(holdingsApi.deleteStockHolding),
    removeEntry: vi.mocked(holdingsApi.deleteStockLot),
    removeWithdrawal: vi.mocked(resultsApi.deleteStockWithdrawal),
    removeEntryTitle: 'Remover compra',
    entryRemoved: 'Compra removida.',
    removeWithdrawalTitle: 'Desfazer venda',
    withdrawalRemoved: 'Venda desfeita.',
  },
  {
    label: 'crypto',
    row: cryptoRow,
    detail: cryptoDetail,
    ledgerEntryId: 'lot-9',
    fetch: vi.mocked(holdingsApi.getCryptoHolding),
    fetchLedger: vi.mocked(holdingsApi.getCryptoLedger),
    setFrozen: vi.mocked(holdingsApi.updateCryptoHolding),
    removeHolding: vi.mocked(holdingsApi.deleteCryptoHolding),
    removeEntry: vi.mocked(holdingsApi.deleteCryptoLot),
    removeWithdrawal: vi.mocked(resultsApi.deleteCryptoWithdrawal),
    removeEntryTitle: 'Remover compra',
    entryRemoved: 'Compra removida.',
    removeWithdrawalTitle: 'Desfazer venda',
    withdrawalRemoved: 'Venda desfeita.',
  },
  {
    label: 'fund',
    row: fundRow,
    detail: fundDetail,
    ledgerEntryId: 'c-1',
    fetch: vi.mocked(holdingsApi.getFundHolding),
    fetchLedger: vi.mocked(holdingsApi.getFundLedger),
    setFrozen: vi.mocked(holdingsApi.updateFundHolding),
    removeHolding: vi.mocked(holdingsApi.deleteFundHolding),
    removeEntry: vi.mocked(holdingsApi.deleteFundContribution),
    removeWithdrawal: vi.mocked(resultsApi.deleteFundWithdrawal),
    removeEntryTitle: 'Remover aporte',
    entryRemoved: 'Aporte removido.',
    removeWithdrawalTitle: 'Desfazer resgate',
    withdrawalRemoved: 'Resgate desfeito.',
  },
]

const otherCalls = (kindCase: KindCase, pick: (other: KindCase) => ApiMock) =>
  kindCases.filter((other) => other !== kindCase).map(pick)

function setup(row: HoldingRow) {
  const onChanged = vi.fn()
  const onRemoved = vi.fn()
  const holding = useHoldingDetail(row, { onChanged, onRemoved })
  return { onChanged, onRemoved, holding }
}

function lastConfirm() {
  return dialogConfirm.mock.lastCall![0]
}

describe('useHoldingDetail', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  describe.each(kindCases)('for a $label holding', (kindCase) => {
    beforeEach(() => {
      kindCase.fetch.mockResolvedValue(kindCase.detail)
      kindCase.fetchLedger.mockResolvedValue(sliceOf([entryOf(kindCase.ledgerEntryId)]))
    })

    it('loads the detail and the first page from its own endpoints', async () => {
      const { holding } = setup(kindCase.row)

      const loading = holding.load()
      expect(holding.loading.value).toBe(true)
      await loading

      expect(kindCase.fetch).toHaveBeenCalledWith(kindCase.row.walletId, kindCase.row.id, {
        inlineErrorStatuses: 'any',
      })
      for (const other of otherCalls(kindCase, (other) => other.fetch)) {
        expect(other).not.toHaveBeenCalled()
      }
      expect(holding.loading.value).toBe(false)
      expect(holding.detail.value).toEqual(kindCase.detail)
      expect(kindCase.fetchLedger).toHaveBeenCalledWith(
        kindCase.row.walletId,
        kindCase.row.id,
        {
          page: 0,
          size: 10,
        },
        { inlineErrorStatuses: 'any' },
      )
      expect(holding.hasMore.value).toBe(false)
      expect(holding.ledger.value.map((entry) => entry.id)).toEqual([kindCase.ledgerEntryId])
      expect(holding.isFund.value).toBe(kindCase.row.kind === 'FUNDS')
    })

    it('freezes the holding, then reloads and reports the change', async () => {
      kindCase.setFrozen.mockResolvedValue(kindCase.detail)
      const { holding, onChanged } = setup(kindCase.row)

      await holding.toggleFrozen()

      expect(kindCase.setFrozen).toHaveBeenCalledWith(kindCase.row.walletId, kindCase.row.id, {
        frozen: true,
      })
      for (const other of otherCalls(kindCase, (other) => other.setFrozen)) {
        expect(other).not.toHaveBeenCalled()
      }
      expect(toastOpen).toHaveBeenCalledWith({
        message: 'Investimento congelado.',
        type: 'is-success',
      })
      expect(kindCase.fetch).toHaveBeenCalledTimes(1)
      expect(onChanged).toHaveBeenCalledTimes(1)
    })

    it('removes the holding on confirm and reports the removal without a toast', async () => {
      kindCase.removeHolding.mockResolvedValue(undefined)
      const { holding, onRemoved, onChanged } = setup(kindCase.row)

      holding.confirmRemoveHolding()
      expect(lastConfirm()).toMatchObject({ title: 'Remover investimento', type: 'is-danger' })
      await lastConfirm().onConfirm()

      expect(kindCase.removeHolding).toHaveBeenCalledWith(kindCase.row.walletId, kindCase.row.id)
      for (const other of otherCalls(kindCase, (other) => other.removeHolding)) {
        expect(other).not.toHaveBeenCalled()
      }
      expect(onRemoved).toHaveBeenCalledTimes(1)
      expect(onChanged).toHaveBeenCalledTimes(1)
      expect(toastOpen).not.toHaveBeenCalled()
    })

    it('removes a ledger entry with the kind wording', async () => {
      kindCase.removeEntry.mockResolvedValue(undefined)
      const { holding, onChanged } = setup(kindCase.row)

      holding.confirmRemoveEntry('entry-1')
      expect(lastConfirm()).toMatchObject({
        title: kindCase.removeEntryTitle,
        confirmText: 'Remover',
      })
      await lastConfirm().onConfirm()

      expect(kindCase.removeEntry).toHaveBeenCalledWith(
        kindCase.row.walletId,
        kindCase.row.id,
        'entry-1',
      )
      for (const other of otherCalls(kindCase, (other) => other.removeEntry)) {
        expect(other).not.toHaveBeenCalled()
      }
      expect(toastOpen).toHaveBeenCalledWith({
        message: kindCase.entryRemoved,
        type: 'is-success',
      })
      expect(onChanged).toHaveBeenCalledTimes(1)
    })

    it('undoes a withdrawal with the kind wording', async () => {
      kindCase.removeWithdrawal.mockResolvedValue(undefined)
      const { holding, onChanged } = setup(kindCase.row)

      holding.confirmRemoveWithdrawal('result-1')
      expect(lastConfirm()).toMatchObject({
        title: kindCase.removeWithdrawalTitle,
        confirmText: 'Desfazer',
      })
      await lastConfirm().onConfirm()

      expect(kindCase.removeWithdrawal).toHaveBeenCalledWith(
        kindCase.row.walletId,
        kindCase.row.id,
        'result-1',
      )
      for (const other of otherCalls(kindCase, (other) => other.removeWithdrawal)) {
        expect(other).not.toHaveBeenCalled()
      }
      expect(toastOpen).toHaveBeenCalledWith({
        message: kindCase.withdrawalRemoved,
        type: 'is-success',
      })
      expect(onChanged).toHaveBeenCalledTimes(1)
    })
  })

  it('leaves loading once a failed fetch settles', async () => {
    vi.mocked(holdingsApi.getStockHolding).mockRejectedValue(new Error('500'))
    const { holding } = setup(stockRow)

    await holding.load()

    expect(holding.loadFailed.value).toBe(true)
    expect(holding.loading.value).toBe(false)
    expect(holding.detail.value).toBeNull()
    expect(holding.ledger.value).toEqual([])
  })

  it('removes a payment, then reports the holding as changed', async () => {
    vi.mocked(incomeApi.remove).mockResolvedValue()
    vi.mocked(holdingsApi.getStockHolding).mockResolvedValue(stockDetail)
    vi.mocked(holdingsApi.getStockLedger).mockResolvedValue(sliceOf([]))
    const { holding, onChanged } = setup(stockRow)

    holding.confirmRemoveIncome('income-1')
    expect(lastConfirm().title).toBe('Remover provento')
    await lastConfirm().onConfirm()

    expect(incomeApi.remove).toHaveBeenCalledWith('wallet-1', 'holding-1', 'income-1')
    expect(toastOpen).toHaveBeenCalledWith({ message: 'Provento removido.', type: 'is-success' })
    expect(onChanged).toHaveBeenCalledTimes(1)
  })

  it('changes nothing when the server refuses to remove a payment', async () => {
    vi.mocked(incomeApi.remove).mockRejectedValue(new Error('409'))
    const { holding, onChanged } = setup(stockRow)

    holding.confirmRemoveIncome('income-1')
    await lastConfirm().onConfirm()

    expect(toastOpen).not.toHaveBeenCalled()
    expect(onChanged).not.toHaveBeenCalled()
    expect(holdingsApi.getStockHolding).not.toHaveBeenCalled()
  })

  it('reads the row at call time, so a refreshed frozen flag unfreezes', async () => {
    vi.mocked(holdingsApi.updateStockHolding).mockResolvedValue(stockDetail)
    vi.mocked(holdingsApi.getStockHolding).mockResolvedValue(stockDetail)
    vi.mocked(holdingsApi.getStockLedger).mockResolvedValue(sliceOf([]))
    const row = ref(stockRow)
    const holding = useHoldingDetail(row, {
      onChanged: vi.fn(),
      onRemoved: vi.fn(),
    })

    row.value = { ...stockRow, frozen: true }
    await holding.toggleFrozen()

    expect(holdingsApi.updateStockHolding).toHaveBeenCalledWith('wallet-1', 'holding-1', {
      frozen: false,
    })
    expect(toastOpen).toHaveBeenCalledWith({
      message: 'Investimento descongelado.',
      type: 'is-success',
    })
  })

  it('reports the change even when the detail cannot be read back', async () => {
    vi.mocked(holdingsApi.updateStockHolding).mockResolvedValue(stockDetail)
    vi.mocked(holdingsApi.getStockHolding).mockRejectedValue(new Error('500'))
    vi.mocked(holdingsApi.getStockLedger).mockResolvedValue(sliceOf([]))
    const { holding, onChanged } = setup(stockRow)

    await expect(holding.toggleFrozen()).rejects.toThrow('500')

    expect(onChanged).toHaveBeenCalledTimes(1)
  })

  it('reports nothing when freezing is rejected', async () => {
    vi.mocked(holdingsApi.updateStockHolding).mockRejectedValue(new Error('500'))
    const { holding, onChanged } = setup(stockRow)

    await expect(holding.toggleFrozen()).rejects.toThrow('500')

    expect(toastOpen).not.toHaveBeenCalled()
    expect(holdingsApi.getStockHolding).not.toHaveBeenCalled()
    expect(onChanged).not.toHaveBeenCalled()
  })

  it('swallows a rejected withdrawal undo without reloading or reporting', async () => {
    vi.mocked(resultsApi.deleteStockWithdrawal).mockRejectedValue(new Error('409'))
    const { holding, onChanged } = setup(stockRow)

    holding.confirmRemoveWithdrawal('result-1')
    await lastConfirm().onConfirm()

    expect(toastOpen).not.toHaveBeenCalled()
    expect(holdingsApi.getStockHolding).not.toHaveBeenCalled()
    expect(onChanged).not.toHaveBeenCalled()
  })

  describe.each(kindCases)('paging the history of a $label holding', (kindCase) => {
    async function loadFirstPage() {
      kindCase.fetch.mockResolvedValue(kindCase.detail)
      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(1, 10), false))
      const { holding } = setup(kindCase.row)
      await holding.load()
      return holding
    }

    function pageRequests() {
      return kindCase.fetchLedger.mock.calls.map((call) => call[2])
    }

    it('appends the following pages of ten until the last one', async () => {
      const holding = await loadFirstPage()

      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(11, 10), false, 1))
      await holding.loadMore()
      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(21, 3), true, 2))
      await holding.loadMore()
      await holding.loadMore()

      expect(pageRequests()).toEqual([
        { page: 0, size: 10 },
        { page: 1, size: 10 },
        { page: 2, size: 10 },
      ])
      expect(holding.entries.value.map((entry) => entry.id)).toEqual(
        entries(1, 23).map((entry) => entry.id),
      )
      expect(holding.hasMore.value).toBe(false)
      expect(holding.loadingPage.value).toBe(false)
    })

    it('never asks for two pages at once', async () => {
      const holding = await loadFirstPage()
      kindCase.fetchLedger.mockReturnValue(new Promise(() => undefined))

      void holding.loadMore()
      void holding.loadMore()

      expect(holding.loadingPage.value).toBe(true)
      expect(pageRequests()).toHaveLength(2)
    })

    it('marks a failed page and asks for the same one again', async () => {
      const holding = await loadFirstPage()
      kindCase.fetchLedger.mockRejectedValueOnce(new Error('500'))

      await holding.loadMore()

      expect(holding.pageFailed.value).toBe(true)
      expect(holding.loadingPage.value).toBe(false)
      expect(holding.entries.value).toHaveLength(10)

      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(11, 2), true, 1))
      await holding.loadMore()

      expect(holding.pageFailed.value).toBe(false)
      expect(holding.entries.value).toHaveLength(12)
      expect(pageRequests().slice(1)).toEqual([
        { page: 1, size: 10 },
        { page: 1, size: 10 },
      ])
    })

    it('reloads every loaded page in one request and goes on from there', async () => {
      const holding = await loadFirstPage()
      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(11, 10), false, 1))
      await holding.loadMore()
      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(21, 10), false, 2))
      await holding.loadMore()

      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(1, 30), false))
      await holding.refresh()
      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(31, 1), true, 3))
      await holding.loadMore()

      expect(pageRequests().slice(3)).toEqual([
        { page: 0, size: 30 },
        { page: 3, size: 10 },
      ])
      expect(holding.entries.value).toHaveLength(31)
    })

    it('counts the pages left after a reload that came back shorter', async () => {
      const holding = await loadFirstPage()
      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(11, 1), true, 1))
      await holding.loadMore()

      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(1, 10)))
      await holding.refresh()
      await holding.refresh()

      expect(pageRequests().slice(2)).toEqual([
        { page: 0, size: 20 },
        { page: 0, size: 10 },
      ])
    })

    it('drops a page that was still loading when a reload started', async () => {
      const holding = await loadFirstPage()
      let deliver: (value: unknown) => void = () => undefined
      kindCase.fetchLedger.mockReturnValueOnce(new Promise((resolve) => (deliver = resolve)))
      const stale = holding.loadMore()

      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(2, 10), false))
      await holding.refresh()
      deliver(sliceOf(entries(11, 10), false, 1))
      await stale

      expect(holding.entries.value.map((entry) => entry.id)).toEqual(
        entries(2, 10).map((entry) => entry.id),
      )
      expect(holding.loadingPage.value).toBe(false)
    })

    it('ignores a page that fails after a reload started', async () => {
      const holding = await loadFirstPage()
      let fail: (reason: unknown) => void = () => undefined
      kindCase.fetchLedger.mockReturnValueOnce(new Promise((_, reject) => (fail = reject)))
      const stale = holding.loadMore()

      await holding.refresh()
      fail(new Error('500'))
      await stale

      expect(holding.pageFailed.value).toBe(false)
    })

    it('asks for no page while a reload is running', async () => {
      const holding = await loadFirstPage()
      kindCase.fetchLedger.mockReturnValue(new Promise(() => undefined))

      void holding.refresh()
      void holding.loadMore()

      expect(pageRequests()).toHaveLength(2)
    })

    it('keeps only the latest of two reloads', async () => {
      const holding = await loadFirstPage()
      let deliver: (value: unknown) => void = () => undefined
      kindCase.fetchLedger.mockReturnValueOnce(new Promise((resolve) => (deliver = resolve)))
      const stale = holding.refresh()

      kindCase.fetchLedger.mockResolvedValue(sliceOf(entries(5, 2)))
      await holding.refresh()
      deliver(sliceOf(entries(1, 10), false))
      await stale

      expect(holding.entries.value).toHaveLength(2)
      expect(holding.hasMore.value).toBe(false)
    })
  })
})
