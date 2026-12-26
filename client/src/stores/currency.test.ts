import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'
import { useCurrencyStore } from './currency'
import { useProfileStore } from './profile'
import { useRatesStore } from './rates'
import { profileApi } from '@/api/profile'

vi.mock('@/api/profile')

describe('useCurrencyStore', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    vi.clearAllMocks()
  })

  it('reads the preference from the profile already loaded for the navbar', async () => {
    vi.mocked(profileApi.getProfile).mockResolvedValue({
      name: 'Arthur',
      email: 'arthur@example.com',
      avatarUrl: null,
      accentColor: 'teal',
      preferredCurrency: 'USD',
    })
    await useProfileStore().load()

    const currencyStore = useCurrencyStore()
    await currencyStore.load()

    expect(currencyStore.displayCurrency).toBe('USD')
    expect(profileApi.getProfile).toHaveBeenCalledOnce()
  })

  it('returns the amount unchanged when the source currency matches the display currency', () => {
    const currencyStore = useCurrencyStore()
    currencyStore.displayCurrency = 'BRL'
    expect(currencyStore.convert(250, 'BRL')).toBe(250)
  })

  it('converts from the rates-anchor currency into a non-anchor display currency', () => {
    const ratesStore = useRatesStore()
    ratesStore.rates = [
      { currencyCode: 'BRL', rate: 1, isBase: true },
      { currencyCode: 'USD', rate: 5, isBase: false },
    ]
    const currencyStore = useCurrencyStore()
    currencyStore.displayCurrency = 'USD'
    expect(currencyStore.convert(100, 'BRL')).toBeCloseTo(20)
  })

  it('converts from a non-anchor currency into the rates-anchor display currency', () => {
    const ratesStore = useRatesStore()
    ratesStore.rates = [
      { currencyCode: 'BRL', rate: 1, isBase: true },
      { currencyCode: 'USD', rate: 5, isBase: false },
    ]
    const currencyStore = useCurrencyStore()
    currencyStore.displayCurrency = 'BRL'
    expect(currencyStore.convert(20, 'USD')).toBeCloseTo(100)
  })

  it('falls back to a 1:1 rate when the currency has no configured row', () => {
    const ratesStore = useRatesStore()
    ratesStore.rates = [{ currencyCode: 'BRL', rate: 1, isBase: true }]
    const currencyStore = useCurrencyStore()
    currencyStore.displayCurrency = 'EUR'
    expect(currencyStore.convert(100, 'BRL')).toBe(100)
  })

  it('setDisplayCurrency persists the new preference via PATCH /profile', async () => {
    vi.mocked(profileApi.updateProfile).mockResolvedValue({
      name: 'Arthur',
      email: 'arthur@example.com',
      avatarUrl: null,
      accentColor: 'teal',
      preferredCurrency: 'USD',
    })
    const currencyStore = useCurrencyStore()
    await currencyStore.setDisplayCurrency('USD')
    expect(profileApi.updateProfile).toHaveBeenCalledWith({ preferredCurrency: 'USD' })
    expect(currencyStore.displayCurrency).toBe('USD')
  })

  it('load() reads the preferred currency from the profile endpoint', async () => {
    vi.mocked(profileApi.getProfile).mockResolvedValue({
      name: 'Arthur',
      email: 'arthur@example.com',
      avatarUrl: null,
      accentColor: 'teal',
      preferredCurrency: 'USD',
    })
    const currencyStore = useCurrencyStore()
    await currencyStore.load()
    expect(currencyStore.displayCurrency).toBe('USD')
    expect(currencyStore.loaded).toBe(true)
  })

  it('load() fetches the profile only once', async () => {
    vi.mocked(profileApi.getProfile).mockResolvedValue({
      name: 'Arthur',
      email: 'arthur@example.com',
      avatarUrl: null,
      accentColor: 'teal',
      preferredCurrency: 'USD',
    })
    const currencyStore = useCurrencyStore()
    await currencyStore.load()
    await currencyStore.load()
    expect(profileApi.getProfile).toHaveBeenCalledTimes(1)
  })

  it('load() clears the loading flag when the profile request fails', async () => {
    vi.mocked(profileApi.getProfile).mockRejectedValue(new Error('network'))
    const currencyStore = useCurrencyStore()
    await currencyStore.load()

    expect(currencyStore.error).toEqual(new Error('network'))
    expect(currencyStore.loading).toBe(false)
    expect(currencyStore.loaded).toBe(false)
  })

  it('setDisplayCurrency skips the API call when the currency is unchanged', async () => {
    const currencyStore = useCurrencyStore()
    await currencyStore.setDisplayCurrency('BRL')
    expect(profileApi.updateProfile).not.toHaveBeenCalled()
  })

  it('hydrate sets the display currency without calling the API', () => {
    const currencyStore = useCurrencyStore()
    currencyStore.hydrate('USD')
    expect(currencyStore.displayCurrency).toBe('USD')
    expect(currencyStore.loaded).toBe(true)
  })
})
