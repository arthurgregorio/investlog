import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useWalletDetailStore } from './walletDetail'
import { walletDetailApi } from '@/api/walletDetail'
import type { WalletDetail } from '@/types'

vi.mock('@/api/walletDetail', () => ({
  walletDetailApi: { get: vi.fn() },
}))

const mockDetail: WalletDetail = {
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
    investmentCount: 0,
  },
}

describe('useWalletDetailStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('starts unloaded with no detail', () => {
    const store = useWalletDetailStore()

    expect(store.detail).toBeNull()
    expect(store.loaded).toBe(false)
    expect(store.loading).toBe(false)
  })

  it('load() fetches the detail for the given wallet', async () => {
    vi.mocked(walletDetailApi.get).mockResolvedValue(mockDetail)
    const store = useWalletDetailStore()

    await store.load('wallet-1')

    expect(walletDetailApi.get).toHaveBeenCalledWith('wallet-1')
    expect(store.detail).toEqual(mockDetail)
    expect(store.loaded).toBe(true)
    expect(store.loading).toBe(false)
  })

  it('marks an unknown wallet as not found and drops the previous one', async () => {
    vi.mocked(walletDetailApi.get).mockResolvedValueOnce(mockDetail).mockResolvedValueOnce(null)
    const store = useWalletDetailStore()
    await store.load('wallet-1')
    expect(store.notFound).toBe(false)

    await store.load('wallet-2')

    expect(store.notFound).toBe(true)
    expect(store.detail).toBeNull()

    store.reset()
    expect(store.notFound).toBe(false)
  })

  it('ignores a not found answer that arrives after another wallet was asked for', async () => {
    let answer!: (detail: WalletDetail | null) => void
    vi.mocked(walletDetailApi.get)
      .mockReturnValueOnce(new Promise((resolve) => (answer = resolve as typeof answer)))
      .mockResolvedValueOnce(mockDetail)
    const store = useWalletDetailStore()

    const older = store.load('missing')
    await store.load('wallet-1')
    answer(null)
    await older

    expect(store.notFound).toBe(false)
    expect(store.detail).toEqual(mockDetail)
  })

  it('says not found, without an error, when a shown wallet stops existing', async () => {
    vi.mocked(walletDetailApi.get).mockResolvedValueOnce(mockDetail).mockResolvedValueOnce(null)
    const store = useWalletDetailStore()
    await store.load('wallet-1')

    await store.refresh()

    expect(store.notFound).toBe(true)
    expect(store.detail).toBeNull()
    expect(store.error).toBeNull()
  })

  it('load() drops the previous wallet while another one loads, and after it fails', async () => {
    vi.mocked(walletDetailApi.get).mockResolvedValueOnce(mockDetail)
    const store = useWalletDetailStore()
    await store.load('wallet-1')
    vi.mocked(walletDetailApi.get).mockRejectedValueOnce(new Error('offline'))

    const loading = store.load('wallet-2')
    expect(store.detail).toBeNull()
    await loading

    expect(store.detail).toBeNull()
  })

  it('refresh() re-requests the wallet currently held', async () => {
    vi.mocked(walletDetailApi.get).mockResolvedValue(mockDetail)
    const store = useWalletDetailStore()
    await store.load('wallet-1')
    vi.mocked(walletDetailApi.get).mockClear()

    await store.refresh()

    expect(walletDetailApi.get).toHaveBeenCalledWith('wallet-1')
  })

  it('refresh() is a no-op before anything is loaded', async () => {
    const store = useWalletDetailStore()

    await store.refresh()

    expect(walletDetailApi.get).not.toHaveBeenCalled()
  })

  it('reset() clears the detail so a stale wallet never renders', async () => {
    vi.mocked(walletDetailApi.get).mockResolvedValue(mockDetail)
    const store = useWalletDetailStore()
    await store.load('wallet-1')

    store.reset()

    expect(store.detail).toBeNull()
    expect(store.loaded).toBe(false)
  })

  it('clears loading when the request fails', async () => {
    vi.mocked(walletDetailApi.get).mockRejectedValue(new Error('boom'))
    const store = useWalletDetailStore()

    await store.load('wallet-1')

    expect(store.error).toEqual(new Error('boom'))

    expect(store.loading).toBe(false)
  })
})
