import { defineStore } from 'pinia'
import { profileApi } from '@/api/profile'
import { useLazyResource } from '@/composables/useLazyResource'
import { useProfileStore } from '@/stores/profile'
import { useRatesStore } from '@/stores/rates'
import { BASE_CURRENCY } from '@/utils/baseCurrency'

export const useCurrencyStore = defineStore('currency', () => {
  const ratesStore = useRatesStore()
  const {
    data: displayCurrency,
    loaded,
    loading,
    error,
    load,
    set: hydrate,
    reset,
  } = useLazyResource(
    async () => {
      const profileStore = useProfileStore()
      await profileStore.load()
      if (!profileStore.profile) throw profileStore.error
      return profileStore.profile.preferredCurrency
    },
    () => 'BRL',
  )

  async function setDisplayCurrency(currencyCode: string) {
    if (currencyCode === displayCurrency.value) return
    const profile = await profileApi.updateProfile({ preferredCurrency: currencyCode })
    useProfileStore().set(profile)
    hydrate(profile.preferredCurrency)
  }

  function rateToAnchor(currencyCode: string): number {
    if (currencyCode === BASE_CURRENCY) return 1
    return ratesStore.rates.find((rate) => rate.currencyCode === currencyCode)?.rate ?? 1
  }

  function convert(amount: number, fromCurrency: string): number {
    if (fromCurrency === displayCurrency.value) return amount
    return amount * (rateToAnchor(fromCurrency) / rateToAnchor(displayCurrency.value))
  }

  return {
    displayCurrency,
    loaded,
    loading,
    error,
    load,
    setDisplayCurrency,
    convert,
    hydrate,
    reset,
  }
})
