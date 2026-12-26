import { defineStore } from 'pinia'
import { computed, shallowReactive } from 'vue'
import { holdingsApi } from '@/api/holdings'
import { useLazyResource } from '@/composables/useLazyResource'
import { compareDisplayNames } from '@/utils/sortHoldingsByDisplayName'
import type { WalletKind } from '@/types'

function heldTypeLabels(kind: WalletKind, hideFrozen: boolean) {
  return useLazyResource<string[]>(
    async () => {
      const rows = await holdingsApi.findAllForReport({
        kind,
        hideFrozen: hideFrozen || undefined,
      })
      const labels = rows
        .map((row) => row.typeLabel)
        .filter((typeLabel): typeLabel is string => typeLabel !== null)
      return [...new Set(labels)].sort(compareDisplayNames)
    },
    () => [],
  )
}

export const useTypeLabelsStore = defineStore('typeLabels', () => {
  const byFilter = shallowReactive(new Map<string, ReturnType<typeof heldTypeLabels>>())

  function load(kind: WalletKind, hideFrozen: boolean) {
    const key = `${kind}:${hideFrozen}`
    const resource = byFilter.get(key) ?? heldTypeLabels(kind, hideFrozen)
    byFilter.set(key, resource)
    return resource.load()
  }

  const labelsOf = computed(
    () => (kind: WalletKind, hideFrozen: boolean) =>
      byFilter.get(`${kind}:${hideFrozen}`)?.data.value ?? [],
  )

  function invalidate() {
    byFilter.forEach((resource) => resource.invalidate())
  }

  function reset() {
    byFilter.forEach((resource) => resource.reset())
    byFilter.clear()
  }

  return { load, labelsOf, invalidate, reset }
})
