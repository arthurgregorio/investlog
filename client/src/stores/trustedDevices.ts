import { defineStore } from 'pinia'
import { authApi } from '@/api/auth'
import { useLazyResource } from '@/composables/useLazyResource'
import type { TrustedDeviceResponse } from '@/types'

export const useTrustedDevicesStore = defineStore('trustedDevices', () => {
  // No `loaded` guard, unlike sibling stores — the list must always refetch on open
  // since another device/session can change it at any time.
  const {
    data: devices,
    loading,
    error,
    refresh: load,
    reset,
  } = useLazyResource<TrustedDeviceResponse[]>(
    () => authApi.fetchTrustedDevices(),
    () => [],
  )

  async function revoke(id: string) {
    await authApi.revokeTrustedDevice(id)
    devices.value = devices.value.filter((device) => device.id !== id)
  }

  return { devices, loading, error, load, revoke, reset }
})
