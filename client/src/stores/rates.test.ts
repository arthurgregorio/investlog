import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useRatesStore } from './rates'
import { ratesApi } from '@/api/rates'

vi.mock('@/api/rates', () => ({
  ratesApi: {
    findAll: vi.fn(),
    upsert: vi.fn(),
  },
}))

const brlRate = { currencyCode: 'BRL', rate: 1 }
const usdRate = { currencyCode: 'USD', rate: 5 }

describe('rates store', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('loads the rates and marks the store as loaded', async () => {
    vi.mocked(ratesApi.findAll).mockResolvedValue([brlRate, usdRate])

    const store = useRatesStore()
    await store.load()

    expect(store.rates).toEqual([brlRate, usdRate])
    expect(store.loaded).toBe(true)
    expect(store.loading).toBe(false)
    expect(store.currencyCodes).toEqual(['BRL', 'USD'])
  })

  it('fetches once when load is called twice in a row', async () => {
    vi.mocked(ratesApi.findAll).mockResolvedValue([brlRate])

    const store = useRatesStore()
    await store.load()
    await store.load()

    expect(ratesApi.findAll).toHaveBeenCalledTimes(1)
  })

  it('fetches again on refresh regardless of the loaded flag', async () => {
    vi.mocked(ratesApi.findAll).mockResolvedValueOnce([brlRate])
    vi.mocked(ratesApi.findAll).mockResolvedValueOnce([brlRate, usdRate])

    const store = useRatesStore()
    await store.load()
    await store.refresh()

    expect(ratesApi.findAll).toHaveBeenCalledTimes(2)
    expect(store.rates).toEqual([brlRate, usdRate])
  })

  it('clears the loading flag and stays unloaded when the request fails', async () => {
    vi.mocked(ratesApi.findAll).mockRejectedValue(new Error('network'))

    const store = useRatesStore()
    await store.load()

    expect(store.error).toEqual(new Error('network'))

    expect(store.loading).toBe(false)
    expect(store.loaded).toBe(false)
    expect(store.rates).toEqual([])
  })

  it('upsertRate replaces a rate that is already in the list', async () => {
    vi.mocked(ratesApi.findAll).mockResolvedValue([brlRate, usdRate])
    const updatedUsdRate = { ...usdRate, rate: 5.5 }
    vi.mocked(ratesApi.upsert).mockResolvedValue(updatedUsdRate)

    const store = useRatesStore()
    await store.load()
    await store.upsertRate('USD', 5.5)

    expect(ratesApi.upsert).toHaveBeenCalledWith('USD', 5.5)
    expect(store.rates).toEqual([brlRate, updatedUsdRate])
  })

  it('upsertRate appends a rate that is not in the list yet', async () => {
    vi.mocked(ratesApi.findAll).mockResolvedValue([brlRate])
    const eurRate = { currencyCode: 'EUR', rate: 6 }
    vi.mocked(ratesApi.upsert).mockResolvedValue(eurRate)

    const store = useRatesStore()
    await store.load()
    await store.upsertRate('EUR', 6)

    expect(store.rates).toEqual([brlRate, eurRate])
  })

  it('upsertRate leaves the list untouched when the request fails', async () => {
    vi.mocked(ratesApi.findAll).mockResolvedValue([brlRate, usdRate])
    vi.mocked(ratesApi.upsert).mockRejectedValue(new Error('invalid rate'))

    const store = useRatesStore()
    await store.load()
    await expect(store.upsertRate('USD', -1)).rejects.toThrow('invalid rate')

    expect(store.rates).toEqual([brlRate, usdRate])
  })
})
