import { defineStore } from 'pinia'
import { computed } from 'vue'
import { ratesApi } from '@/api/rates'
import { useLazyResource } from '@/composables/useLazyResource'
import type { CurrencyRate } from '@/types'

export const useRatesStore = defineStore('rates', () => {
  const {
    data: rates,
    loaded,
    loading,
    error,
    load,
    revalidate,
    refresh,
    reset,
  } = useLazyResource<CurrencyRate[]>(
    () => ratesApi.findAll(),
    () => [],
  )

  const currencyCodes = computed(() => rates.value.map((rate) => rate.currencyCode))

  async function upsertRate(currencyCode: string, rate: number): Promise<void> {
    const updated = await ratesApi.upsert(currencyCode, rate)
    const index = rates.value.findIndex((r) => r.currencyCode === currencyCode)
    if (index >= 0) {
      rates.value = rates.value.map((r) => (r.currencyCode === currencyCode ? updated : r))
    } else {
      rates.value = [...rates.value, updated]
    }
  }

  return {
    rates,
    loaded,
    loading,
    error,
    currencyCodes,
    load,
    revalidate,
    refresh,
    upsertRate,
    reset,
  }
})
