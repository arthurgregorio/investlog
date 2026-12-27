import { defineStore } from 'pinia'
import { fixedIncomeApi } from '@/api/fixedIncome'
import { useLazyResource } from '@/composables/useLazyResource'
import type { FixedIncomeSummary } from '@/types'

export const useFixedIncomeStore = defineStore('fixedIncome', () => {
  const {
    data: summary,
    loaded,
    loading,
    error,
    load,
    revalidate,
    invalidate,
    reset,
  } = useLazyResource<FixedIncomeSummary | null>(
    () => fixedIncomeApi.find(),
    () => null,
  )

  return { summary, loaded, loading, error, load, revalidate, invalidate, reset }
})
