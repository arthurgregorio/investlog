import { defineStore } from 'pinia'
import { configurationsApi } from '@/api/configurations'
import { useLazyResource } from '@/composables/useLazyResource'

export const useConfigurationsStore = defineStore('configurations', () => {
  const {
    data: values,
    loaded,
    loading,
    error,
    load,
    revalidate,
    reset,
  } = useLazyResource<Record<string, string>>(
    async () => {
      const configurations = await configurationsApi.findAll()
      return Object.fromEntries(
        configurations.map((configuration) => [configuration.key, configuration.value]),
      )
    },
    () => ({}),
  )

  async function updateConfiguration(key: string, value: string) {
    const updated = await configurationsApi.update(key, value)
    values.value = { ...values.value, [updated.key]: updated.value }
  }

  return { values, loaded, loading, error, load, revalidate, updateConfiguration, reset }
})
