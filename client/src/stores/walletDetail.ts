import { defineStore } from 'pinia'
import { computed } from 'vue'
import { walletDetailApi } from '@/api/walletDetail'
import { useLazyResource } from '@/composables/useLazyResource'
import type { WalletDetail } from '@/types'

export const useWalletDetailStore = defineStore('walletDetail', () => {
  let requestedId: string | null = null
  const resource = useLazyResource<WalletDetail | null>(
    () => walletDetailApi.get(requestedId!),
    () => null,
  )

  function load(walletId: string) {
    if (walletId === requestedId) return resource.revalidate()
    requestedId = walletId
    resource.reset()
    return resource.refresh()
  }

  async function loadIfStale() {
    if (requestedId) await resource.load()
  }

  async function refresh() {
    if (requestedId) await resource.refresh()
  }

  function reset() {
    requestedId = null
    resource.reset()
  }

  const notFound = computed(() => resource.loaded.value && resource.data.value === null)

  return {
    notFound,
    detail: resource.data,
    loading: resource.loading,
    loaded: resource.loaded,
    error: resource.error,
    load,
    loadIfStale,
    refresh,
    invalidate: resource.invalidate,
    reset,
  }
})
