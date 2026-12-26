import { defineStore } from 'pinia'
import { computed } from 'vue'
import { assetTypesApi } from '@/api/assetTypes'
import { useCombinedResources } from '@/composables/useCombinedResources'
import { useLazyResource } from '@/composables/useLazyResource'
import { useTypeLabelsStore } from '@/stores/typeLabels'
import type { AssetType, HoldingType, WalletKind } from '@/types'

export const useTypesListStore = defineStore('typesList', () => {
  const holdingTypesResource = useLazyResource<HoldingType[]>(
    () => assetTypesApi.findAllHoldingTypes(),
    () => [],
  )
  const segmentsResource = useLazyResource<AssetType[]>(
    () => assetTypesApi.findAllSegments(),
    () => [],
  )
  const holdingTypes = holdingTypesResource.data
  const segments = segmentsResource.data
  const { loaded, loading, error, load, revalidate, refresh, invalidate, reset } =
    useCombinedResources([holdingTypesResource, segmentsResource])

  const typesForKind = computed(
    () => (kind: WalletKind) =>
      holdingTypes.value.filter((holdingType) => holdingType.kinds.includes(kind)),
  )

  async function addHoldingType(name: string, kinds: WalletKind[]): Promise<HoldingType> {
    const created = await assetTypesApi.createHoldingType(name, kinds)
    holdingTypes.value = [...holdingTypes.value, created]
    return created
  }

  async function updateHoldingType(
    id: string,
    name: string,
    kinds: WalletKind[],
  ): Promise<HoldingType> {
    const updated = await assetTypesApi.updateHoldingType(id, name, kinds)
    useTypeLabelsStore().invalidate()
    holdingTypes.value = holdingTypes.value.map((holdingType) =>
      holdingType.id === id ? updated : holdingType,
    )
    return updated
  }

  async function removeHoldingType(id: string): Promise<void> {
    await assetTypesApi.removeHoldingType(id)
    useTypeLabelsStore().invalidate()
    holdingTypes.value = holdingTypes.value.filter((holdingType) => holdingType.id !== id)
  }

  async function addSegment(name: string): Promise<AssetType> {
    const created = await assetTypesApi.createSegment(name)
    segments.value = [...segments.value, created]
    return created
  }

  async function updateSegment(id: string, name: string): Promise<AssetType> {
    const updated = await assetTypesApi.updateSegment(id, name)
    segments.value = segments.value.map((segment) => (segment.id === id ? updated : segment))
    return updated
  }

  async function removeSegment(id: string): Promise<void> {
    await assetTypesApi.removeSegment(id)
    segments.value = segments.value.filter((segment) => segment.id !== id)
  }

  return {
    holdingTypes,
    segments,
    typesForKind,
    loaded,
    loading,
    error,
    load,
    revalidate,
    refresh,
    invalidate,
    reset,
    addHoldingType,
    updateHoldingType,
    removeHoldingType,
    addSegment,
    updateSegment,
    removeSegment,
  }
})
